package com.example.data

import android.content.Context
import com.example.auth.SupabaseAuthManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

enum class BackendConnectionState {
    NOT_CONFIGURED,
    READY,
    CONNECTING,
    CONNECTED,
    ERROR,
}

data class BackendStatus(
    val state: BackendConnectionState = BackendConnectionState.NOT_CONFIGURED,
    val message: String = "Connecting to Supabase…",
    val userEmail: String? = null,
    val userName: String? = null,
    val lastSyncedAtMs: Long? = null,
    val realtimeConnected: Boolean = false,
    val realtimeNote: String? = null,
    val webUrl: String? = null,
)

data class RemoteMe(
    val userId: String,
    val email: String?,
    val approved: Boolean,
)

data class RemoteProfile(
    val id: String,
    val displayName: String,
    val waterGlasses: Int,
    val waterOn: String?,
    val ateOn: String?,
    val dinnerOn: String?,
    val bedTime: String?,
    val wakeTime: String?,
)

data class RemotePartyState(
    val partyMode: Boolean,
    val radioStationId: String?,
    val drinkUser1: Int,
    val drinkUser2: Int,
    val webUrl: String? = null,
)

data class RemotePlaybackSync(
    val remoteQueueId: String?,
    val url: String?,
    val title: String?,
    val startedAtMs: Long?,
    val explicitPositionSec: Long?,
    val isPaused: Boolean = false,
    val updatedAtMs: Long? = null,
)

data class RemoteActivityStat(
    val userId: String,
    val activity: String,
    val seconds: Long,
    val sessions: Long,
    val longestSeconds: Long,
)

data class RemoteRoomStatus(
    val id: String,
    val label: String,
    val emoji: String,
    val groupLabel: String,
    val sortOrder: Int,
    val removed: Boolean = false,
)

data class RemoteRoomSnapshot(
    val me: RemoteMe?,
    val profiles: List<RemoteProfile>,
    val party: RemotePartyState?,
    val nowPlaying: JSONObject?,
    val queueItems: List<JSONObject>,
    val myVotes: Map<String, Int>,
    val reactionsByQueueId: Map<String, Triple<Int, Int, Int>>,
    val chatMessages: List<JSONObject>,
    val recommendations: List<JSONObject>,
    val activeSessions: List<JSONObject>,
    val customStations: List<JSONObject>,
    val drinkPhotos: List<JSONObject> = emptyList(),
    val nowPlayingId: String? = null,
    val playbackSync: RemotePlaybackSync? = null,
    val roomStatuses: List<RemoteRoomStatus> = emptyList(),
    val roomStatusesSynced: Boolean = false,
)

class HttpAuthException(
    val code: Int,
    override val message: String,
) : IllegalStateException(message)

/**
 * Direct Supabase client using PostgREST (`/rest/v1/...`) and PostgreSQL RPCs (`/rest/v1/rpc/...`).
 * Sends `apikey: <publishableKey>` and `Authorization: Bearer <Supabase user JWT>` on every call.
 * All access is gated server-side by PostgreSQL RLS (`public.is_approved()`).
 */
object SupabaseClient {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    internal val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .pingInterval(25, TimeUnit.SECONDS)
            .build()
    }

    val isConfigured: Boolean
        get() = SupabaseConfig.isConfigured

    fun todayIsoDate(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun nowIsoTimestamp(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())

    fun parseIsoToMillis(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
        )
        for (pattern in patterns) {
            runCatching {
                val fmt = SimpleDateFormat(pattern, Locale.US)
                if (pattern.endsWith("'Z'")) fmt.timeZone = TimeZone.getTimeZone("UTC")
                fmt.parse(iso)?.time
            }.getOrNull()?.let { return it }
        }
        return null
    }

    internal fun normalizeReactionKind(raw: String): String = when (raw.trim().lowercase(Locale.US)) {
        "laugh", "😂" -> "laugh"
        "angry", "😡" -> "angry"
        "cry", "😭" -> "cry"
        else -> raw.trim().take(32)
    }

    private fun encodeFilterValue(value: String): String =
        URLEncoder.encode(value, "UTF-8")

    private suspend fun executePostgrest(
        context: Context,
        method: String,
        pathWithQuery: String,
        body: String? = null,
        prefer: String? = null,
    ): String {
        if (!SupabaseConfig.isConfigured) {
            throw IllegalStateException("Supabase is not configured.")
        }

        fun runOnce(token: String): Response {
            val reqBody = body?.toRequestBody(jsonMediaType)
            val builder = Request.Builder()
                .url("${SupabaseConfig.supabaseUrl}$pathWithQuery")
                .header("apikey", SupabaseConfig.supabaseKey)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
            if (!prefer.isNullOrBlank()) {
                builder.header("Prefer", prefer)
            }
            if (body != null || method == "POST" || method == "PATCH") {
                builder.header("Content-Type", "application/json")
            }
            when (method) {
                "GET" -> builder.get()
                "POST" -> builder.post(reqBody ?: "{}".toRequestBody(jsonMediaType))
                "PATCH" -> builder.patch(reqBody ?: "{}".toRequestBody(jsonMediaType))
                "DELETE" -> if (reqBody != null) builder.delete(reqBody) else builder.delete()
                else -> builder.method(method, reqBody)
            }
            return http.newCall(builder.build()).execute()
        }

        val token = SupabaseAuthManager.getFreshAccessToken(context, forceRefresh = false)
            ?: throw HttpAuthException(401, "Please sign in with Google first.")

        runOnce(token).use { res ->
            if (res.code == 401) {
                val refreshed = SupabaseAuthManager.getFreshAccessToken(context, forceRefresh = true)
                    ?: throw HttpAuthException(401, "Session expired — please sign in again.")
                runOnce(refreshed).use { retryRes ->
                    val retryBody = retryRes.body?.string().orEmpty()
                    if (retryRes.code == 401 || retryRes.code == 403) {
                        throw HttpAuthException(retryRes.code, "Access denied.")
                    }
                    if (!retryRes.isSuccessful) {
                        throw IllegalStateException("HTTP ${retryRes.code}: ${retryBody.ifBlank { retryRes.message }}")
                    }
                    return retryBody
                }
            }
            val raw = res.body?.string().orEmpty()
            if (res.code == 403) {
                throw HttpAuthException(403, "Access denied.")
            }
            if (!res.isSuccessful) {
                throw IllegalStateException("HTTP ${res.code}: ${raw.ifBlank { res.message }}")
            }
            return raw
        }
    }

    internal fun isAuthorizedMe(me: RemoteMe?, expectedUserId: String): Boolean {
        if (me == null) return false
        if (expectedUserId.isBlank()) return false
        if (!me.approved) return false
        if (me.userId != expectedUserId) return false
        return true
    }

    internal fun parseMe(obj: JSONObject?): RemoteMe? {
        if (obj == null) return null
        val uid = obj.optString("userId").ifBlank { obj.optString("id") }
        if (uid.isBlank() || uid == "null") return null
        val approved = obj.opt("approved") == true
        return RemoteMe(
            userId = uid,
            email = obj.optNullableString("email"),
            approved = approved,
        )
    }

    suspend fun verifyAuthorizedUser(
        context: Context,
        expectedUserId: String,
    ): Result<RemoteMe> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured || expectedUserId.isBlank()) {
            return@withContext Result.failure(HttpAuthException(403, "Access denied."))
        }
        try {
            val token = SupabaseAuthManager.getFreshAccessToken(context, forceRefresh = false)
                ?: return@withContext Result.failure(HttpAuthException(401, "Please sign in with Google first."))
            val authUser = SupabaseAuthManager.fetchAuthUser(token).getOrElse { err ->
                if (err is CancellationException) throw err
                val refreshed = SupabaseAuthManager.getFreshAccessToken(context, forceRefresh = true)
                    ?: return@withContext Result.failure(HttpAuthException(401, "Session expired."))
                SupabaseAuthManager.fetchAuthUser(refreshed).getOrElse {
                    return@withContext Result.failure(HttpAuthException(401, "Session expired."))
                }
            }
            if (authUser.uid != expectedUserId) {
                return@withContext Result.failure(HttpAuthException(403, "Access denied."))
            }
            val approvedRaw = executePostgrest(
                context = context,
                method = "POST",
                pathWithQuery = "/rest/v1/rpc/is_approved",
                body = "{}",
            ).trim()
            if (approvedRaw != "true") {
                return@withContext Result.failure(HttpAuthException(403, "Access denied."))
            }
            Result.success(
                RemoteMe(
                    userId = authUser.uid,
                    email = authUser.email,
                    approved = true,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpAuthException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pullRoomSnapshot(context: Context): Result<RemoteRoomSnapshot> = withContext(Dispatchers.IO) {
        try {
            val session = SupabaseAuthManager.currentSession(context)
                ?: return@withContext Result.failure(HttpAuthException(401, "Please sign in with Google first."))
            val uid = session.userId
            val encodedUid = encodeFilterValue(uid)

            val snapshot = coroutineScope {
                val approvedDef = async {
                    executePostgrest(context, "POST", "/rest/v1/rpc/is_approved", "{}").trim()
                }
                val profilesDef = async {
                    executePostgrest(context, "GET", "/rest/v1/profiles?select=*&order=created_at.asc,id.asc")
                }
                val partyDef = async {
                    executePostgrest(context, "GET", "/rest/v1/party_state?id=eq.1&select=*")
                }
                val queueDef = async {
                    executePostgrest(
                        context,
                        "GET",
                        "/rest/v1/queue_items?status=in.(playing,queued)&select=*&order=score.desc,created_at.asc&limit=100",
                    )
                }
                val votesDef = async {
                    executePostgrest(
                        context,
                        "GET",
                        "/rest/v1/votes?user_id=eq.$encodedUid&select=queue_item_id,value",
                    )
                }
                val chatDef = async {
                    executePostgrest(
                        context,
                        "GET",
                        "/rest/v1/chat_messages?select=*&order=created_at.desc&limit=60",
                    )
                }
                val actDef = async {
                    executePostgrest(
                        context,
                        "GET",
                        "/rest/v1/activity_sessions?ended_at=is.null&select=*&order=started_at.desc",
                    )
                }
                val recDef = async {
                    executePostgrest(
                        context,
                        "GET",
                        "/rest/v1/recommendations?removed=eq.false&select=*&order=created_at.desc&limit=100",
                    )
                }
                val stationsDef = async {
                    executePostgrest(
                        context,
                        "GET",
                        "/rest/v1/radio_stations?removed=eq.false&select=*&order=created_at.asc&limit=200",
                    )
                }
                val photosDef = async {
                    executePostgrest(
                        context,
                        "GET",
                        "/rest/v1/drink_photos?removed=eq.false&select=*&order=created_at.desc&limit=10",
                    )
                }
                val roomStatusesDef = async {
                    runCatching {
                        executePostgrest(
                            context,
                            "GET",
                            "/rest/v1/room_statuses?select=*&order=sort_order.asc,created_at.asc",
                        )
                    }
                }

                if (approvedDef.await() != "true") {
                    throw HttpAuthException(403, "Access denied.")
                }

                val profilesArr = JSONArray(profilesDef.await().ifBlank { "[]" })
                val partyArr = JSONArray(partyDef.await().ifBlank { "[]" })
                val partyObj = partyArr.optJSONObject(0)
                val queueRawArr = JSONArray(queueDef.await().ifBlank { "[]" })
                val votesArr = JSONArray(votesDef.await().ifBlank { "[]" })
                val chatDescArr = JSONArray(chatDef.await().ifBlank { "[]" })
                val actArr = JSONArray(actDef.await().ifBlank { "[]" })
                val recArr = JSONArray(recDef.await().ifBlank { "[]" })
                val stationsArr = JSONArray(stationsDef.await().ifBlank { "[]" })
                val photosArr = JSONArray(photosDef.await().ifBlank { "[]" })
                val roomStatusesResult = roomStatusesDef.await()
                val roomStatusesSynced = roomStatusesResult.isSuccess
                val roomStatusesParsed = roomStatusesResult.getOrNull()?.let { raw ->
                    runCatching { parseRoomStatuses(JSONArray(raw.ifBlank { "[]" })) }.getOrNull()
                }
                val finalRoomStatusesSynced = roomStatusesSynced && roomStatusesParsed != null
                val finalRoomStatuses = roomStatusesParsed.orEmpty()

                var nowPlayingObj: JSONObject? = null
                val queuedArr = JSONArray()
                val queueIds = mutableListOf<String>()
                for (i in 0 until queueRawArr.length()) {
                    val row = queueRawArr.optJSONObject(i) ?: continue
                    val id = row.optString("id").takeIf { it.isNotBlank() && it != "null" }
                    if (id != null) queueIds.add(id)
                    if (nowPlayingObj == null && row.optString("status").equals("playing", ignoreCase = true)) {
                        nowPlayingObj = row
                    } else {
                        queuedArr.put(row)
                    }
                }

                val reactionsArr = if (queueIds.isNotEmpty()) {
                    val inList = queueIds.joinToString(",")
                    runCatching {
                        JSONArray(
                            executePostgrest(
                                context,
                                "GET",
                                "/rest/v1/video_reactions?queue_item_id=in.($inList)&select=queue_item_id,emoji",
                            ).ifBlank { "[]" }
                        )
                    }.getOrDefault(JSONArray())
                } else {
                    JSONArray()
                }

                val chatChronoArr = JSONArray()
                for (i in chatDescArr.length() - 1 downTo 0) {
                    chatDescArr.optJSONObject(i)?.let { chatChronoArr.put(it) }
                }

                val root = JSONObject()
                    .put(
                        "me",
                        JSONObject()
                            .put("userId", uid)
                            .put("email", session.email)
                            .put("approved", true),
                    )
                    .put("profiles", profilesArr)
                    .put("queue", queuedArr)
                    .put("votes", votesArr)
                    .put("video_reactions", reactionsArr)
                    .put("chat_messages", chatChronoArr)
                    .put("activity_sessions", actArr)
                    .put("recommendations", recArr)
                    .put("radio_stations", stationsArr)
                    .put("drink_photos", photosArr)
                if (partyObj != null) root.put("party_state", partyObj)
                if (nowPlayingObj != null) root.put("now_playing", nowPlayingObj)

                val parsed = parseSnapshot(root).copy(
                    roomStatuses = finalRoomStatuses,
                    roomStatusesSynced = finalRoomStatusesSynced,
                )
                if (partyObj != null) {
                    SupabaseConfig.updateSyncedWebUrl(context, parsed.party?.webUrl)
                }
                parsed
            }
            Result.success(snapshot)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun parseSnapshot(json: JSONObject): RemoteRoomSnapshot {
        val me = parseMe(json.optJSONObject("me"))

        val profiles = json.optJSONArray("profiles").toObjectList().map {
            RemoteProfile(
                id = it.optString("id"),
                displayName = it.optString("display_name").ifBlank { it.optString("displayName") },
                waterGlasses = it.optInt("water_glasses", it.optInt("waterGlasses", 0)),
                waterOn = it.optNullableString("water_on") ?: it.optNullableString("waterOn"),
                ateOn = it.optNullableString("ate_on") ?: it.optNullableString("ateOn"),
                dinnerOn = it.optNullableString("dinner_on") ?: it.optNullableString("dinnerOn"),
                bedTime = it.optNullableString("bed_time") ?: it.optNullableString("bedTime"),
                wakeTime = it.optNullableString("wake_time") ?: it.optNullableString("wakeTime"),
            )
        }

        val partyObj = json.optJSONObject("party_state") ?: json.optJSONObject("party")
        val party = partyObj?.let {
            val vd = it.optJSONObject("virtual_drinks")
            val d1 = when {
                it.has("drink_count_user_1") -> it.optInt("drink_count_user_1", 0)
                it.has("drinkUser1") -> it.optInt("drinkUser1", 0)
                vd != null -> vd.optInt("user_1", vd.optInt("rafael", 0))
                else -> 0
            }
            val d2 = when {
                it.has("drink_count_user_2") -> it.optInt("drink_count_user_2", 0)
                it.has("drinkUser2") -> it.optInt("drinkUser2", 0)
                vd != null -> vd.optInt("user_2", vd.optInt("texas", 0))
                else -> 0
            }
            RemotePartyState(
                partyMode = it.optBoolean("party_mode", it.optBoolean("partyMode", false)),
                radioStationId = it.optNullableString("radio_station_id") ?: it.optNullableString("radioStationId"),
                drinkUser1 = d1,
                drinkUser2 = d2,
                webUrl = SupabaseConfig.normalizeWebUrl(
                    it.optNullableString("web_url") ?: it.optNullableString("webUrl")
                ),
            )
        }

        val nowPlaying = json.optJSONObject("now_playing")
            ?: json.optJSONObject("nowPlaying")
            ?: json.optJSONObject("current_video")
            ?: json.optJSONObject("currentVideo")
            ?: json.optJSONObject("playing_item")
            ?: json.optJSONObject("playingItem")
        val queueItems = (
            json.optJSONArray("queue")
                ?: json.optJSONArray("queue_items")
                ?: json.optJSONArray("queueItems")
            ).toObjectList()
        val nowPlayingId = nowPlaying?.optNullableString("id")
            ?: json.optNullableString("now_playing_id")
            ?: json.optNullableString("nowPlayingId")
            ?: (json.opt("now_playing") as? String)?.takeIf { it.isNotBlank() && it != "null" }
            ?: (json.opt("nowPlaying") as? String)?.takeIf { it.isNotBlank() && it != "null" }
            ?: partyObj?.optNullableString("now_playing_id")
            ?: partyObj?.optNullableString("nowPlayingId")
            ?: partyObj?.optNullableString("current_queue_id")
            ?: partyObj?.optNullableString("currentQueueId")
            ?: partyObj?.optNullableString("playing_queue_item_id")
            ?: queueItems.firstOrNull { it.optString("status").equals("playing", ignoreCase = true) }
                ?.optNullableString("id")

        val playbackSync = extractPlaybackSync(
            root = json,
            partyObj = partyObj,
            nowPlaying = nowPlaying,
            nowPlayingId = nowPlayingId,
            queueItems = queueItems,
        )

        val myVotes = mutableMapOf<String, Int>()
        json.optJSONObject("myVotes")?.let { votesObj ->
            val keys = votesObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                myVotes[k] = votesObj.optInt(k, 0)
            }
        }
        json.optJSONArray("votes").toObjectList().forEach { v ->
            val qid = v.optString("queue_item_id").ifBlank { v.optString("queueItemId") }
            if (qid.isNotBlank()) myVotes[qid] = v.optInt("value", 0)
        }
        queueItems.forEach { q ->
            val qid = q.optString("id")
            if (qid.isNotBlank() && (q.has("my_vote") || q.has("myVote"))) {
                myVotes[qid] = q.optInt("my_vote", q.optInt("myVote", 0))
            }
        }

        val reactionsMap = mutableMapOf<String, Triple<Int, Int, Int>>()
        fun tallyReaction(qid: String, emoji: String, count: Int = 1) {
            if (qid.isBlank()) return
            val cur = reactionsMap[qid] ?: Triple(0, 0, 0)
            reactionsMap[qid] = when (emoji) {
                "😂", "laugh" -> cur.copy(first = cur.first + count)
                "😡", "angry" -> cur.copy(second = cur.second + count)
                "😭", "cry" -> cur.copy(third = cur.third + count)
                else -> cur
            }
        }
        (json.optJSONArray("video_reactions") ?: json.optJSONArray("reactions")).toObjectList().forEach { row ->
            val qid = row.optString("queue_item_id").ifBlank { row.optString("queueItemId") }
            tallyReaction(qid, row.optString("emoji"), row.optInt("count", 1))
        }

        val chats = (json.optJSONArray("chat_messages") ?: json.optJSONArray("chatMessages")).toObjectList()
        val recs = json.optJSONArray("recommendations").toObjectList()
        val activeSessions = (json.optJSONArray("activity_sessions") ?: json.optJSONArray("activeSessions")).toObjectList()
        val stations = (json.optJSONArray("radio_stations") ?: json.optJSONArray("customStations")).toObjectList()
        val drinkPhotos = json.optJSONArray("drink_photos").toObjectList()

        return RemoteRoomSnapshot(
            me = me,
            profiles = profiles,
            party = party,
            nowPlaying = nowPlaying,
            queueItems = queueItems,
            myVotes = myVotes,
            reactionsByQueueId = reactionsMap,
            chatMessages = chats,
            recommendations = recs,
            activeSessions = activeSessions,
            customStations = stations,
            drinkPhotos = drinkPhotos,
            nowPlayingId = nowPlayingId,
            playbackSync = playbackSync,
        )
    }

    private fun extractPlaybackSync(
        root: JSONObject,
        partyObj: JSONObject?,
        nowPlaying: JSONObject?,
        nowPlayingId: String?,
        queueItems: List<JSONObject>,
    ): RemotePlaybackSync? {
        val playbackObj = root.optJSONObject("playback")
            ?: root.optJSONObject("video_sync")
            ?: root.optJSONObject("videoSync")
            ?: root.optJSONObject("player_state")
            ?: root.optJSONObject("playerState")
        val queuePlaying = queueItems.firstOrNull { it.optString("status").equals("playing", ignoreCase = true) }
            ?: nowPlayingId?.let { id -> queueItems.firstOrNull { it.optString("id") == id } }
        val activeObj = nowPlaying ?: queuePlaying

        val resolvedId = activeObj?.optNullableString("id")
            ?: playbackObj?.optNullableString("queue_item_id")
            ?: playbackObj?.optNullableString("queueItemId")
            ?: playbackObj?.optNullableString("id")
            ?: nowPlayingId
        val resolvedUrl = activeObj?.optNullableString("url")
            ?: playbackObj?.optNullableString("url")
            ?: partyObj?.optNullableString("current_video_url")
            ?: partyObj?.optNullableString("video_url")
        if (resolvedId == null && resolvedUrl == null) return null

        val resolvedTitle = activeObj?.optNullableString("title")
            ?: playbackObj?.optNullableString("title")
            ?: resolvedUrl

        val startedAtMs = parseTimestampFromAny(
            activeObj,
            "played_at",
            "playedAt",
            "started_at",
            "startedAt",
            "playback_started_at",
            "playbackStartedAt",
        ) ?: parseTimestampFromAny(
            playbackObj,
            "started_at",
            "startedAt",
            "played_at",
            "playedAt",
            "playback_started_at",
            "playbackStartedAt",
        ) ?: parseTimestampFromAny(
            partyObj,
            "video_started_at",
            "videoStartedAt",
            "playback_started_at",
            "playbackStartedAt",
        )

        val explicitPositionSec = parseSecondsFromAny(
            playbackObj,
            "position_sec",
            "positionSec",
            "current_time",
            "currentTime",
            "playback_position",
            "playbackPosition",
            "seek_sec",
            "seekSec",
            "elapsed_sec",
            "elapsedSec",
        ) ?: parseSecondsFromAny(
            activeObj,
            "position_sec",
            "positionSec",
            "current_time",
            "currentTime",
            "playback_position",
            "playbackPosition",
            "seek_sec",
            "seekSec",
            "elapsed_sec",
            "elapsedSec",
        ) ?: parseSecondsFromAny(
            partyObj,
            "video_position_sec",
            "videoPositionSec",
            "playback_position",
            "playbackPosition",
        )

        val updatedAtMs = parseTimestampFromAny(
            playbackObj,
            "updated_at",
            "updatedAt",
            "synced_at",
            "syncedAt",
        ) ?: parseTimestampFromAny(
            activeObj,
            "updated_at",
            "updatedAt",
        )

        val isPaused = extractPausedFlag(playbackObj)
            ?: extractPausedFlag(activeObj)
            ?: extractPausedFlag(partyObj)
            ?: false

        return RemotePlaybackSync(
            remoteQueueId = resolvedId,
            url = resolvedUrl,
            title = resolvedTitle,
            startedAtMs = startedAtMs,
            explicitPositionSec = explicitPositionSec,
            isPaused = isPaused,
            updatedAtMs = updatedAtMs,
        )
    }

    private fun parseTimestampFromAny(obj: JSONObject?, vararg keys: String): Long? {
        if (obj == null) return null
        for (key in keys) {
            if (!obj.has(key) || obj.isNull(key)) continue
            val raw = obj.opt(key) ?: continue
            when (raw) {
                is Number -> {
                    val v = raw.toLong()
                    if (v > 0L) return if (v < 10_000_000_000L) v * 1000L else v
                }
                is String -> {
                    val trimmed = raw.trim()
                    if (trimmed.isBlank() || trimmed == "null") continue
                    trimmed.toLongOrNull()?.let { num ->
                        if (num > 0L) return if (num < 10_000_000_000L) num * 1000L else num
                    }
                    parseIsoToMillis(trimmed)?.let { return it }
                }
            }
        }
        return null
    }

    private fun parseSecondsFromAny(obj: JSONObject?, vararg keys: String): Long? {
        if (obj == null) return null
        for (key in keys) {
            if (!obj.has(key) || obj.isNull(key)) continue
            val raw = obj.opt(key) ?: continue
            val parsed = when (raw) {
                is Number -> raw.toDouble()
                is String -> raw.trim().toDoubleOrNull()
                else -> null
            }
            if (parsed != null && parsed.isFinite() && parsed >= 0.0) {
                return parsed.toLong()
            }
        }
        return null
    }

    private fun extractPausedFlag(obj: JSONObject?): Boolean? {
        if (obj == null) return null
        listOf("is_paused", "isPaused", "paused").forEach { key ->
            if (obj.has(key) && !obj.isNull(key)) {
                val raw = obj.opt(key)
                if (raw is Boolean) return raw
            }
        }
        listOf("is_playing", "isPlaying").forEach { key ->
            if (obj.has(key) && !obj.isNull(key)) {
                val raw = obj.opt(key)
                if (raw is Boolean) return !raw
            }
        }
        return null
    }

    // ── Direct PostgREST & RPC Mutations ────────────────────────────────────

    private fun requireSessionUserId(context: Context): String =
        SupabaseAuthManager.currentSession(context)?.userId
            ?: throw HttpAuthException(401, "Please sign in with Google first.")

    suspend fun sendHeartbeat(context: Context): Result<Unit> = runApi {
        val uid = encodeFilterValue(requireSessionUserId(context))
        executePostgrest(
            context = context,
            method = "PATCH",
            pathWithQuery = "/rest/v1/profiles?id=eq.$uid",
            body = JSONObject().put("last_seen_at", nowIsoTimestamp()).toString(),
            prefer = "return=minimal",
        )
    }

    suspend fun closeStaleActivity(context: Context): Result<Unit> = runApi {
        executePostgrest(context, "POST", "/rest/v1/rpc/close_stale_activity", "{}")
    }

    suspend fun touchPlayback(context: Context): Result<Unit> = runApi {
        executePostgrest(context, "POST", "/rest/v1/rpc/touch_playback", "{}")
    }

    suspend fun resumePlayback(context: Context): Result<Unit> = runApi {
        executePostgrest(context, "POST", "/rest/v1/rpc/resume_playback", "{}")
    }

    suspend fun patchParty(context: Context, patch: JSONObject): Result<Unit> = runApi {
        if (!patch.has("updated_at")) {
            patch.put("updated_at", nowIsoTimestamp())
        }
        executePostgrest(
            context = context,
            method = "PATCH",
            pathWithQuery = "/rest/v1/party_state?id=eq.1",
            body = patch.toString(),
            prefer = "return=minimal",
        )
    }

    suspend fun setPartyMode(context: Context, on: Boolean): Result<Unit> =
        patchParty(context, JSONObject().put("party_mode", on))

    suspend fun setSharedRadioStation(context: Context, stationId: String?): Result<Unit> {
        val body = JSONObject()
        if (stationId == null) body.put("radio_station_id", JSONObject.NULL)
        else body.put("radio_station_id", stationId)
        return patchParty(context, body)
    }

    suspend fun setWebUrl(context: Context, rawUrl: String?): Result<Unit> {
        val normalized = SupabaseConfig.normalizeWebUrl(rawUrl)
        val body = JSONObject()
        if (normalized == null) body.put("web_url", JSONObject.NULL)
        else body.put("web_url", normalized)
        return patchParty(context, body).onSuccess {
            SupabaseConfig.updateSyncedWebUrl(context, normalized)
        }
    }

    suspend fun adjustDrinks(context: Context, delta: Int): Result<Unit> = runApi {
        executePostgrest(
            context = context,
            method = "POST",
            pathWithQuery = "/rest/v1/rpc/adjust_drinks",
            body = JSONObject().put("p_delta", delta).toString(),
        )
    }

    suspend fun triggerCheers(context: Context): Result<Unit> = runApi {
        val uid = requireSessionUserId(context)
        executePostgrest(
            context = context,
            method = "POST",
            pathWithQuery = "/rest/v1/beer_cheers",
            body = JSONObject().put("user_id", uid).toString(),
            prefer = "return=minimal",
        )
    }

    suspend fun startActivity(context: Context, activityId: String): Result<Unit> = runApi {
        executePostgrest(
            context = context,
            method = "POST",
            pathWithQuery = "/rest/v1/rpc/start_activity",
            body = JSONObject().put("p_activity", activityId.trim().take(40)).toString(),
        )
    }

    suspend fun stopActivity(context: Context): Result<Unit> = runApi {
        executePostgrest(context, "POST", "/rest/v1/rpc/stop_activity", "{}")
    }

    internal fun parseRoomStatuses(arr: JSONArray): List<RemoteRoomStatus> =
        arr.toObjectList().mapNotNull { obj ->
            val id = obj.optString("id").trim()
            val label = obj.optString("label").trim()
            if (id.isEmpty() || label.isEmpty()) return@mapNotNull null
            RemoteRoomStatus(
                id = id,
                label = label,
                emoji = obj.optString("emoji").trim().ifBlank { "✨" },
                groupLabel = obj.optString("group_label").ifBlank { obj.optString("groupLabel") }.trim().ifBlank { "Custom" },
                sortOrder = obj.optInt("sort_order", obj.optInt("sortOrder", 0)),
                removed = obj.optBoolean("removed", false),
            )
        }

    internal fun parseActivityStats(arr: JSONArray): List<RemoteActivityStat> =
        arr.toObjectList().mapNotNull { obj ->
            val userId = obj.optString("user_id").ifBlank { obj.optString("userId") }.trim()
            val activity = obj.optString("activity").trim()
            if (userId.isEmpty() || activity.isEmpty()) return@mapNotNull null
            RemoteActivityStat(
                userId = userId,
                activity = activity,
                seconds = obj.optLong("seconds", 0L),
                sessions = obj.optLong("sessions", 0L),
                longestSeconds = obj.optLong("longest_seconds", obj.optLong("longestSeconds", 0L)),
            )
        }

    suspend fun fetchActivityStats(
        context: Context,
        fromIso: String = "1970-01-01T00:00:00.000Z",
    ): Result<List<RemoteActivityStat>> = withContext(Dispatchers.IO) {
        try {
            val raw = executePostgrest(
                context = context,
                method = "POST",
                pathWithQuery = "/rest/v1/rpc/activity_stats",
                body = JSONObject().put("p_from", fromIso).toString(),
            )
            Result.success(parseActivityStats(JSONArray(raw.ifBlank { "[]" })))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addRoomStatus(
        context: Context,
        id: String,
        label: String,
        emoji: String,
        groupLabel: String,
        sortOrder: Int,
    ): Result<Unit> = runApi {
        val uid = requireSessionUserId(context)
        executePostgrest(
            context = context,
            method = "POST",
            pathWithQuery = "/rest/v1/room_statuses",
            body = JSONObject()
                .put("id", id)
                .put("label", label)
                .put("emoji", emoji)
                .put("group_label", groupLabel)
                .put("sort_order", sortOrder)
                .put("removed", false)
                .put("created_by", uid)
                .put("updated_at", nowIsoTimestamp())
                .toString(),
            prefer = "return=minimal",
        )
    }

    suspend fun updateRoomStatus(
        context: Context,
        id: String,
        patch: JSONObject,
    ): Result<Unit> = runApi {
        val body = JSONObject(patch.toString())
        if (!body.has("updated_at")) {
            body.put("updated_at", nowIsoTimestamp())
        }
        executePostgrest(
            context = context,
            method = "PATCH",
            pathWithQuery = "/rest/v1/room_statuses?id=eq.${encodeFilterValue(id)}",
            body = body.toString(),
            prefer = "return=minimal",
        )
    }

    suspend fun updateProfile(context: Context, patch: JSONObject): Result<Unit> = runApi {
        val uid = encodeFilterValue(requireSessionUserId(context))
        executePostgrest(
            context = context,
            method = "PATCH",
            pathWithQuery = "/rest/v1/profiles?id=eq.$uid",
            body = patch.toString(),
            prefer = "return=minimal",
        )
    }

    suspend fun sendChatMessage(context: Context, body: String): Result<Unit> = runApi {
        val uid = requireSessionUserId(context)
        executePostgrest(
            context = context,
            method = "POST",
            pathWithQuery = "/rest/v1/chat_messages",
            body = JSONObject()
                .put("user_id", uid)
                .put("body", body.trim().take(2000))
                .toString(),
            prefer = "return=minimal",
        )
    }

    suspend fun addQueueItem(
        context: Context,
        title: String,
        url: String,
        playNow: Boolean = false,
        thumbnail: String? = null,
    ): Result<Unit> = runApi {
        val uid = requireSessionUserId(context)
        val domain = runCatching { URI(url).host?.removePrefix("www.") ?: "link" }.getOrDefault("link")
        val mediaType = when {
            url.contains("youtu") -> "youtube"
            url.contains("vimeo") -> "vimeo"
            url.contains("twitch") -> "twitch"
            url.contains("spotify") -> "spotify"
            else -> "link"
        }
        val body = JSONObject()
            .put("url", url.trim())
            .put("title", title.trim().take(240))
            .put("domain", domain.take(120))
            .put("media_type", mediaType)
            .put("status", "queued")
            .put("added_by", uid)
        if (!thumbnail.isNullOrBlank()) {
            body.put("thumbnail", thumbnail.take(1000))
        }
        val insertedRaw = executePostgrest(
            context = context,
            method = "POST",
            pathWithQuery = "/rest/v1/queue_items",
            body = body.toString(),
            prefer = if (playNow) "return=representation" else "return=minimal",
        )
        if (playNow) {
            val insertedId = runCatching { JSONArray(insertedRaw).optJSONObject(0)?.optString("id") }
                .getOrNull()
                ?.takeIf { it.isNotBlank() && it != "null" }
            if (insertedId != null) {
                executePostgrest(
                    context = context,
                    method = "POST",
                    pathWithQuery = "/rest/v1/rpc/play_item",
                    body = JSONObject().put("p_id", insertedId).toString(),
                )
            }
        }
        insertedRaw
    }

    suspend fun playQueueItem(context: Context, remoteQueueId: String): Result<Unit> = runApi {
        executePostgrest(
            context = context,
            method = "POST",
            pathWithQuery = "/rest/v1/rpc/play_item",
            body = JSONObject().put("p_id", remoteQueueId).toString(),
        )
    }

    suspend fun playNextQueueItem(context: Context, finishedId: String): Result<Unit> = runApi {
        executePostgrest(
            context = context,
            method = "POST",
            pathWithQuery = "/rest/v1/rpc/play_next",
            body = JSONObject().put("p_finished", finishedId).toString(),
        )
    }

    suspend fun voteQueueItem(context: Context, remoteQueueId: String, value: Int): Result<Unit> = runApi {
        val uid = requireSessionUserId(context)
        executePostgrest(
            context = context,
            method = "POST",
            pathWithQuery = "/rest/v1/votes?on_conflict=queue_item_id,user_id",
            body = JSONObject()
                .put("queue_item_id", remoteQueueId)
                .put("user_id", uid)
                .put("value", value)
                .toString(),
            prefer = "resolution=merge-duplicates,return=minimal",
        )
    }

    suspend fun removeQueueItem(
        context: Context,
        remoteQueueId: String,
        ownerUserId: String? = null,
    ): Result<Unit> = runApi {
        val ownerFilter = ownerUserId?.takeIf { it.isNotBlank() }?.let { "&added_by=eq.${encodeFilterValue(it)}" }.orEmpty()
        executePostgrest(
            context = context,
            method = "PATCH",
            pathWithQuery = "/rest/v1/queue_items?id=eq.${encodeFilterValue(remoteQueueId)}$ownerFilter",
            body = JSONObject().put("status", "removed").toString(),
            prefer = "return=minimal",
        )
    }

    suspend fun sendReaction(context: Context, remoteQueueId: String, kindOrEmoji: String): Result<Unit> = runApi {
        val uid = requireSessionUserId(context)
        val canonical = normalizeReactionKind(kindOrEmoji)
        executePostgrest(
            context = context,
            method = "POST",
            pathWithQuery = "/rest/v1/video_reactions",
            body = JSONObject()
                .put("queue_item_id", remoteQueueId)
                .put("user_id", uid)
                .put("emoji", canonical)
                .toString(),
            prefer = "return=minimal",
        )
    }

    suspend fun addRecommendation(context: Context, title: String, note: String? = null): Result<Unit> = runApi {
        val uid = requireSessionUserId(context)
        executePostgrest(
            context = context,
            method = "POST",
            pathWithQuery = "/rest/v1/recommendations",
            body = JSONObject()
                .put("created_by", uid)
                .put("title", title.trim().take(200))
                .put("note", note.orEmpty().trim().take(1000))
                .toString(),
            prefer = "return=minimal",
        )
    }

    suspend fun toggleRecommendation(
        context: Context,
        remoteId: String,
        done: Boolean,
        ownerUserId: String? = null,
    ): Result<Unit> = runApi {
        val ownerFilter = ownerUserId?.takeIf { it.isNotBlank() }?.let { "&created_by=eq.${encodeFilterValue(it)}" }.orEmpty()
        executePostgrest(
            context = context,
            method = "PATCH",
            pathWithQuery = "/rest/v1/recommendations?id=eq.${encodeFilterValue(remoteId)}$ownerFilter",
            body = JSONObject().put("done", done).toString(),
            prefer = "return=minimal",
        )
    }

    suspend fun removeRecommendation(
        context: Context,
        remoteId: String,
        ownerUserId: String? = null,
    ): Result<Unit> = runApi {
        val ownerFilter = ownerUserId?.takeIf { it.isNotBlank() }?.let { "&created_by=eq.${encodeFilterValue(it)}" }.orEmpty()
        executePostgrest(
            context = context,
            method = "PATCH",
            pathWithQuery = "/rest/v1/recommendations?id=eq.${encodeFilterValue(remoteId)}$ownerFilter",
            body = JSONObject().put("removed", true).toString(),
            prefer = "return=minimal",
        )
    }

    suspend fun addCustomStation(
        context: Context,
        name: String,
        streamUrl: String,
        categoryId: String,
        genre: String = "pop",
    ): Result<Unit> = runApi {
        val uid = requireSessionUserId(context)
        executePostgrest(
            context = context,
            method = "POST",
            pathWithQuery = "/rest/v1/radio_stations",
            body = JSONObject()
                .put("name", name.trim())
                .put("stream_url", streamUrl.trim())
                .put("category", categoryId)
                .put("genre", genre)
                .put("added_by", uid)
                .toString(),
            prefer = "return=minimal",
        )
    }

    suspend fun removeCustomStation(
        context: Context,
        remoteId: String,
        ownerUserId: String? = null,
    ): Result<Unit> = runApi {
        val ownerFilter = ownerUserId?.takeIf { it.isNotBlank() }?.let { "&added_by=eq.${encodeFilterValue(it)}" }.orEmpty()
        executePostgrest(
            context = context,
            method = "PATCH",
            pathWithQuery = "/rest/v1/radio_stations?id=eq.${encodeFilterValue(remoteId)}$ownerFilter",
            body = JSONObject().put("removed", true).toString(),
            prefer = "return=minimal",
        )
    }

    suspend fun fetchCuntyBetsTables(
        context: Context,
    ): Triple<List<CuntyBetsWallet>, List<CuntyBetsBet>, List<CuntyBetsEvent>> = withContext(Dispatchers.IO) {
        coroutineScope {
            val walletsDef = async {
                executePostgrest(
                    context = context,
                    method = "GET",
                    pathWithQuery = "/rest/v1/cuntybets_wallets?select=*&order=balance_cents.desc,bets_won.desc",
                )
            }
            val betsDef = async {
                executePostgrest(
                    context = context,
                    method = "GET",
                    pathWithQuery = "/rest/v1/cuntybets_bets?select=*&order=created_at.desc&limit=120",
                )
            }
            val eventsDef = async {
                executePostgrest(
                    context = context,
                    method = "GET",
                    pathWithQuery = "/rest/v1/cuntybets_events?select=*&order=created_at.desc&limit=40",
                )
            }
            val walletsArr = JSONArray(walletsDef.await().ifBlank { "[]" })
            val betsArr = JSONArray(betsDef.await().ifBlank { "[]" })
            val eventsArr = JSONArray(eventsDef.await().ifBlank { "[]" })
            val wallets = walletsArr.toObjectList().mapNotNull { CuntyBetsEngine.parseWallet(it) }
            val bets = betsArr.toObjectList().mapNotNull { CuntyBetsEngine.parseBet(it) }
            val events = eventsArr.toObjectList().mapNotNull { CuntyBetsEngine.parseEvent(it) }
            Triple(wallets, bets, events)
        }
    }

    // ── Direct YouTube Search, Public oEmbed & Thumbnails ───────────────────

    suspend fun fetchLinkMeta(context: Context, url: String): Result<JSONObject> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = url.trim()
            val detected = OmnibarSearchEngine.detectMediaLink(trimmed)
            val endpoint = when {
                trimmed.contains("youtu.be", ignoreCase = true) || trimmed.contains("youtube.com", ignoreCase = true) ->
                    "https://www.youtube.com/oembed?format=json&url="
                trimmed.contains("vimeo.com", ignoreCase = true) ->
                    "https://vimeo.com/api/oembed.json?url="
                trimmed.contains("dailymotion.com", ignoreCase = true) ->
                    "https://www.dailymotion.com/services/oembed?format=json&url="
                trimmed.contains("open.spotify.com", ignoreCase = true) ->
                    "https://open.spotify.com/oembed?url="
                else -> null
            }
            if (endpoint != null) {
                val req = Request.Builder()
                    .url("$endpoint${URLEncoder.encode(trimmed, "UTF-8")}")
                    .header("Accept", "application/json")
                    .get()
                    .build()
                runCatching {
                    http.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) return@use null
                        val json = JSONObject(res.body?.string().orEmpty())
                        JSONObject().apply {
                            put(
                                "title",
                                json.optString("title").takeIf { it.isNotBlank() && it != "null" }
                                    ?: detected?.fallbackTitle
                                    ?: trimmed
                            )
                            val thumb = json.optString("thumbnail_url")
                                .takeIf { it.startsWith("https://") }
                                ?: detected?.thumbnailUrl
                            if (!thumb.isNullOrBlank()) put("thumbnail", thumb)
                        }
                    }
                }.getOrNull()?.let { return@runCatching it }
            }

            // Optional fallback to synced web server's /api/link-meta if configured
            val webUrl = SupabaseConfig.getSyncedWebUrl(context)
            val token = SupabaseAuthManager.getFreshAccessToken(context, forceRefresh = false)
            if (webUrl != null && token != null) {
                runCatching {
                    val req = Request.Builder()
                        .url("$webUrl/api/link-meta")
                        .header("Authorization", "Bearer $token")
                        .header("Accept", "application/json")
                        .header("Content-Type", "application/json")
                        .post(JSONObject().put("url", trimmed).toString().toRequestBody(jsonMediaType))
                        .build()
                    http.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) return@use null
                        JSONObject(res.body?.string().orEmpty())
                    }
                }.getOrNull()?.let { return@runCatching it }
            }

            JSONObject().put("title", detected?.fallbackTitle ?: trimmed).apply {
                if (!detected?.thumbnailUrl.isNullOrBlank()) put("thumbnail", detected?.thumbnailUrl)
            }
        }
    }

    suspend fun searchYouTube(
        context: Context,
        query: String,
        limit: Int = 6,
        suggestLimit: Int = 5,
    ): Result<YouTubeOmnibarResult> = withContext(Dispatchers.IO) {
        val clean = OmnibarSearchEngine.normalizeQuery(query)
        if (clean.length < 2) {
            return@withContext Result.success(YouTubeOmnibarResult(clean, emptyList(), emptyList()))
        }
        val safeLimit = limit.coerceIn(1, 12)
        val safeSuggestLimit = suggestLimit.coerceIn(0, 10)
        val encoded = URLEncoder.encode(clean, "UTF-8")

        val direct = coroutineScope {
            val suggestionsDef = async {
                if (safeSuggestLimit > 0) fetchDirectYouTubeSuggestions(encoded, safeSuggestLimit) else emptyList()
            }
            val videosDef = async {
                fetchDirectYouTubeVideos(clean, safeLimit)
            }
            YouTubeOmnibarResult(
                query = clean,
                suggestions = suggestionsDef.await(),
                videos = videosDef.await(),
            )
        }
        if (direct.suggestions.isNotEmpty() || direct.videos.isNotEmpty()) {
            return@withContext Result.success(direct)
        }

        // Optional fallback to synced web server's /api/youtube/search if configured
        val webUrl = SupabaseConfig.getSyncedWebUrl(context)
        val token = SupabaseAuthManager.getFreshAccessToken(context, forceRefresh = false)
        if (webUrl != null && token != null) {
            runCatching {
                val req = Request.Builder()
                    .url("$webUrl/api/youtube/search?q=$encoded&limit=$safeLimit&suggestLimit=$safeSuggestLimit")
                    .header("Authorization", "Bearer $token")
                    .header("Accept", "application/json")
                    .get()
                    .build()
                http.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) error("HTTP ${res.code}")
                    OmnibarSearchEngine.parseBackendResponse(res.body?.string().orEmpty())
                }
            }.onSuccess { return@withContext Result.success(it) }
        }

        Result.success(direct)
    }

    private fun fetchDirectYouTubeSuggestions(encodedQuery: String, limit: Int): List<String> {
        val req = Request.Builder()
            .url("https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&q=$encodedQuery")
            .header("Accept", "application/json")
            .get()
            .build()
        return runCatching {
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                OmnibarSearchEngine.parseSuggestResponse(res.body?.string().orEmpty(), limit)
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchDirectYouTubeVideos(query: String, limit: Int): List<YouTubeSearchVideo> {
        val bodyJson = JSONObject()
            .put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", "WEB")
                        .put("clientVersion", "2.20240701.00.00")
                        .put("hl", "en"),
                ),
            )
            .put("query", query)
            .toString()
        val req = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()
        return runCatching {
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                OmnibarSearchEngine.parseInnerTubeSearchResponse(res.body?.string().orEmpty(), limit)
            }
        }.getOrDefault(emptyList())
    }

    /** Downloads YouTube thumbnail bytes from allowlisted hosts without sending any auth headers. */
    suspend fun fetchThumbnailBytes(url: String): ByteArray? = withContext(Dispatchers.IO) {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return@withContext null
        val host = uri.host?.lowercase(Locale.US).orEmpty()
        if (!uri.scheme.equals("https", ignoreCase = true)) return@withContext null
        if (host != "i.ytimg.com" && host != "img.youtube.com") return@withContext null
        val req = Request.Builder().url(uri.toString()).get().build()
        runCatching {
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val bytes = res.body?.bytes() ?: return@use null
                if (bytes.isEmpty() || bytes.size > 512 * 1024) null else bytes
            }
        }.getOrNull()
    }

    private suspend fun runApi(block: suspend () -> String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            block()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun JSONArray?.toObjectList(): List<JSONObject> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optJSONObject(it) }
    }

    private fun JSONObject.optNullableString(key: String): String? =
        optString(key).takeIf { it.isNotBlank() && it != "null" }
}
