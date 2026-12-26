package com.example.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

sealed interface SupabaseRealtimeEvent {
    data object Joined : SupabaseRealtimeEvent
    data class JoinError(
        val reason: String,
        val isAuthExpired: Boolean,
        val isAuthInvalid: Boolean,
    ) : SupabaseRealtimeEvent
    data class PostgresChange(
        val table: String,
        val eventType: String,
        val record: JSONObject?,
        val oldRecord: JSONObject?,
    ) : SupabaseRealtimeEvent
    data class Broadcast(
        val event: String,
        val payload: JSONObject,
    ) : SupabaseRealtimeEvent
    data class SystemStatus(
        val extension: String,
        val status: String,
        val message: String,
    ) : SupabaseRealtimeEvent
    data class ChannelClosed(val unexpected: Boolean) : SupabaseRealtimeEvent
    data class Failure(val reason: String, val httpCode: Int?) : SupabaseRealtimeEvent
}

/**
 * Supabase Realtime Phoenix v1.0.0 WebSocket client (`realtime:room:shared`).
 * Mirrors `src/lib/room-client.ts` in `together-on-air` for 100% web ↔ Android parity.
 */
object SupabaseRealtimeClient {
    const val ROOM_TOPIC = "realtime:room:shared"
    const val HEARTBEAT_INTERVAL_MS = 25_000L
    const val MAX_BROADCAST_BYTES = 4096

    val SUBSCRIBED_TABLES: List<String> = listOf(
        "profiles",
        "party_state",
        "queue_items",
        "votes",
        "video_reactions",
        "beer_cheers",
        "chat_messages",
        "activity_sessions",
        "room_statuses",
        "recommendations",
        "radio_stations",
        "drink_photos",
        "cuntybets_wallets",
        "cuntybets_bets",
        "cuntybets_events",
    )

    internal fun buildRealtimeWsUrl(supabaseUrl: String, apiKey: String): String? {
        val trimmedUrl = supabaseUrl.trim().trimEnd('/')
        val trimmedKey = apiKey.trim()
        if (!SupabaseConfig.isSafeBaseUrl(trimmedUrl) || trimmedKey.isBlank()) return null
        val uri = runCatching { URI(trimmedUrl) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.US) ?: return null
        val authority = uri.rawAuthority?.takeIf { it.isNotBlank() } ?: return null
        val wsScheme = if (uri.scheme.equals("http", ignoreCase = true) &&
            (host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2")
        ) {
            "ws"
        } else {
            "wss"
        }
        val encodedKey = URLEncoder.encode(trimmedKey, "UTF-8")
        return "$wsScheme://$authority/realtime/v1/websocket?apikey=$encodedKey&vsn=1.0.0"
    }

    internal fun buildJoinFrame(
        accessToken: String,
        ref: String,
        joinRef: String,
        tables: List<String> = SUBSCRIBED_TABLES,
    ): String {
        val pgChanges = JSONArray()
        tables.forEach { table ->
            pgChanges.put(
                JSONObject()
                    .put("event", "*")
                    .put("schema", "public")
                    .put("table", table)
            )
        }
        val config = JSONObject()
            .put("broadcast", JSONObject().put("ack", false).put("self", false))
            .put("presence", JSONObject().put("enabled", false))
            .put("postgres_changes", pgChanges)
            .put("private", false)

        val payload = JSONObject()
            .put("config", config)
            .put("access_token", accessToken)

        return JSONObject()
            .put("topic", ROOM_TOPIC)
            .put("event", "phx_join")
            .put("payload", payload)
            .put("ref", ref)
            .put("join_ref", joinRef)
            .toString()
    }

    internal fun buildHeartbeatFrame(ref: String): String =
        JSONObject()
            .put("topic", "phoenix")
            .put("event", "heartbeat")
            .put("payload", JSONObject())
            .put("ref", ref)
            .toString()

    internal fun buildAccessTokenFrame(
        accessToken: String,
        ref: String,
        joinRef: String,
    ): String =
        JSONObject()
            .put("topic", ROOM_TOPIC)
            .put("event", "access_token")
            .put("payload", JSONObject().put("access_token", accessToken))
            .put("ref", ref)
            .put("join_ref", joinRef)
            .toString()

    internal fun buildBroadcastFrame(
        eventName: String,
        innerPayload: JSONObject,
        ref: String,
        joinRef: String,
    ): String? {
        val frame = JSONObject()
            .put("topic", ROOM_TOPIC)
            .put("event", "broadcast")
            .put(
                "payload",
                JSONObject()
                    .put("type", "broadcast")
                    .put("event", eventName)
                    .put("payload", innerPayload),
            )
            .put("ref", ref)
            .put("join_ref", joinRef)
            .toString()
        if (frame.toByteArray(Charsets.UTF_8).size > MAX_BROADCAST_BYTES) return null
        return frame
    }

    internal fun buildRoomBroadcastFrame(
        channel: String,
        event: String,
        payload: JSONObject,
        ref: String,
        joinRef: String,
    ): String? {
        val wrapper = JSONObject()
            .put("channel", channel)
            .put("event", event)
            .put("payload", payload)
        return buildBroadcastFrame("room:broadcast", wrapper, ref, joinRef)
    }

    internal fun parseIncomingFrame(
        raw: String,
        expectedJoinRef: String,
    ): SupabaseRealtimeEvent? {
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val event = json.optString("event")
        val topic = json.optString("topic")
        val payload = json.optJSONObject("payload")

        return when (event) {
            "phx_reply" -> {
                if (topic != ROOM_TOPIC || json.optString("ref") != expectedJoinRef) {
                    return null
                }
                val status = payload?.optString("status").orEmpty()
                if (status == "ok") {
                    SupabaseRealtimeEvent.Joined
                } else {
                    val reason = payload?.optJSONObject("response")?.optString("reason")
                        ?.takeIf { it.isNotBlank() && it != "null" }
                        ?: "Channel join rejected"
                    val lower = reason.lowercase(Locale.US)
                    val isExpired = lower.contains("invalidjwtexpiration") || lower.contains("expired")
                    val isInvalid = !isExpired && (
                        lower.contains("malformedjwt") ||
                            lower.contains("jwtsignatureerror") ||
                            lower.contains("unauthorized")
                        )
                    SupabaseRealtimeEvent.JoinError(
                        reason = reason,
                        isAuthExpired = isExpired,
                        isAuthInvalid = isInvalid,
                    )
                }
            }
            "postgres_changes" -> {
                val data = payload?.optJSONObject("data") ?: return null
                val table = data.optString("table").takeIf { it.isNotBlank() } ?: return null
                val changeType = data.optString("type").ifBlank { "*" }
                val record = data.optJSONObject("record")
                val oldRecord = data.optJSONObject("old_record")
                SupabaseRealtimeEvent.PostgresChange(
                    table = table,
                    eventType = changeType,
                    record = record,
                    oldRecord = oldRecord,
                )
            }
            "broadcast" -> {
                val bEvent = payload?.optString("event")?.takeIf { it.isNotBlank() } ?: return null
                val inner = payload.optJSONObject("payload") ?: JSONObject()
                SupabaseRealtimeEvent.Broadcast(event = bEvent, payload = inner)
            }
            "system" -> {
                SupabaseRealtimeEvent.SystemStatus(
                    extension = payload?.optString("extension").orEmpty(),
                    status = payload?.optString("status").orEmpty(),
                    message = payload?.optString("message").orEmpty(),
                )
            }
            "phx_error", "phx_close" -> {
                if (topic.isBlank() || topic == ROOM_TOPIC) {
                    SupabaseRealtimeEvent.ChannelClosed(unexpected = true)
                } else {
                    null
                }
            }
            else -> null
        }
    }

    fun connect(
        accessToken: String,
        onEvent: (SupabaseRealtimeEvent) -> Unit,
    ): SupabaseRealtimeSession? {
        val wsUrl = buildRealtimeWsUrl(SupabaseConfig.supabaseUrl, SupabaseConfig.supabaseKey) ?: return null
        val session = SupabaseRealtimeSession(wsUrl = wsUrl, initialAccessToken = accessToken, onEvent = onEvent)
        session.start()
        return session
    }
}

class SupabaseRealtimeSession(
    private val wsUrl: String,
    private val initialAccessToken: String,
    private val onEvent: (SupabaseRealtimeEvent) -> Unit,
) {
    private val refCounter = AtomicLong(1L)
    private val joinRef: String = refCounter.getAndIncrement().toString()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    private var closedByClient = false
    private var heartbeatJob: Job? = null

    private fun nextRef(): String = refCounter.getAndIncrement().toString()

    internal fun start() {
        val request = Request.Builder().url(wsUrl).build()
        webSocket = SupabaseClient.http.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (closedByClient) {
                        webSocket.close(1000, "client_disconnect")
                        return
                    }
                    val joinFrame = SupabaseRealtimeClient.buildJoinFrame(
                        accessToken = initialAccessToken,
                        ref = joinRef,
                        joinRef = joinRef,
                    )
                    webSocket.send(joinFrame)
                    startHeartbeatLoop()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (closedByClient) return
                    val event = SupabaseRealtimeClient.parseIncomingFrame(text, joinRef) ?: return
                    onEvent(event)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    stopHeartbeatLoop()
                    if (!closedByClient) {
                        onEvent(SupabaseRealtimeEvent.ChannelClosed(unexpected = true))
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    stopHeartbeatLoop()
                    if (!closedByClient) {
                        onEvent(
                            SupabaseRealtimeEvent.Failure(
                                reason = t.message ?: response?.message ?: "Realtime disconnected",
                                httpCode = response?.code,
                            )
                        )
                    }
                }
            },
        )
    }

    private fun startHeartbeatLoop() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && !closedByClient) {
                delay(SupabaseRealtimeClient.HEARTBEAT_INTERVAL_MS)
                val ws = webSocket ?: break
                ws.send(SupabaseRealtimeClient.buildHeartbeatFrame(nextRef()))
            }
        }
    }

    private fun stopHeartbeatLoop() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    fun pushAccessToken(accessToken: String): Boolean {
        if (closedByClient || accessToken.isBlank() || accessToken.startsWith("sb_")) return false
        val ws = webSocket ?: return false
        return ws.send(SupabaseRealtimeClient.buildAccessTokenFrame(accessToken, nextRef(), joinRef))
    }

    fun sendBigDick(payload: JSONObject): Boolean {
        if (closedByClient) return false
        val ws = webSocket ?: return false
        val frame = SupabaseRealtimeClient.buildBroadcastFrame("big_dick", payload, nextRef(), joinRef)
            ?: return false
        return ws.send(frame)
    }

    fun sendRoomBroadcast(channel: String, event: String, payload: JSONObject = JSONObject()): Boolean {
        if (closedByClient) return false
        val ws = webSocket ?: return false
        val frame = SupabaseRealtimeClient.buildRoomBroadcastFrame(channel, event, payload, nextRef(), joinRef)
            ?: return false
        return ws.send(frame)
    }

    fun close() {
        closedByClient = true
        stopHeartbeatLoop()
        runCatching { webSocket?.close(1000, "client_disconnect") }
        webSocket = null
        scope.cancel()
    }
}
