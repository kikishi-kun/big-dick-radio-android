package com.example.data

import com.example.BuildConfig
import com.example.auth.getFreshFirebaseIdToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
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
    val message: String = "Set BACKEND_API_URL in AI Studio Secrets",
    val userEmail: String? = null,
    val userName: String? = null,
    val lastSyncedAtMs: Long? = null,
    val wsConnected: Boolean = false,
    val specSummary: String? = null,
    val serverVersion: String? = null,
    val maxPhotoBytes: Long? = null,
    val wsPath: String? = null,
    val wsNote: String? = null,
)

data class RemoteApiSpec(
    val version: String?,
    val codename: String?,
    val wsPath: String,
    val maxPhotoBytes: Long?,
    val endpointCount: Int,
    val writableTables: Set<String>,
    val serverOnlyTables: Set<String>,
    val rpcs: Set<String>,
    val radioCategories: List<String>,
    val featureFlags: Map<String, Boolean>,
    val fetchedAtMs: Long = System.currentTimeMillis(),
) {
    val totalTables: Int get() = (writableTables + serverOnlyTables).size

    fun toSummary(): String {
        val parts = mutableListOf<String>()
        if (!version.isNullOrBlank()) parts.add("v$version")
        if (endpointCount > 0) parts.add("$endpointCount endpoints")
        if (totalTables > 0) parts.add("$totalTables tables")
        if (rpcs.isNotEmpty()) parts.add("${rpcs.size} RPCs")
        return parts.joinToString(" · ").ifBlank { "Contract discovered" }
    }
}

data class RemoteMe(
    val userId: String,
    val firebaseUid: String?,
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
)

class HttpAuthException(
    val code: Int,
    override val message: String,
) : IllegalStateException(message)

/**
 * Client for the web app's Cloud SQL REST API + real-time WebSocket.
 * Authenticates every API request and WS session with a Firebase Auth ID token
 * (`Authorization: Bearer <token>`, project `gen-lang-client-0663377190`).
 */
object CloudSqlApiClient {
    private const val MAX_WS_RELAY_BYTES = 4096
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .pingInterval(25, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    var cachedSpec: RemoteApiSpec? = null
        private set

    val baseUrl: String
        get() = BuildConfig.BACKEND_API_URL.trim().trimEnd('/')

    private fun isLoopbackHost(host: String): Boolean {
        val normalized = host.lowercase(Locale.US)
        return normalized == "localhost" || normalized == "127.0.0.1" || normalized == "10.0.2.2"
    }

    internal fun isSafeBaseUrl(rawUrl: String): Boolean {
        if (rawUrl.isBlank() || rawUrl.contains("YOUR_BACKEND_API_URL")) return false
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return false
        return scheme == "https" || (scheme == "http" && isLoopbackHost(host))
    }

    internal fun resolveSafeWsUrl(rawBaseUrl: String, rawPath: String?): String? {
        if (!isSafeBaseUrl(rawBaseUrl)) return null
        val baseUri = runCatching { URI(rawBaseUrl) }.getOrNull() ?: return null
        val baseHost = baseUri.host?.lowercase(Locale.US) ?: return null
        val baseAuthority = baseUri.rawAuthority?.takeIf { it.isNotBlank() } ?: return null
        val expectedWsScheme = if (baseUri.scheme.equals("http", ignoreCase = true) && isLoopbackHost(baseHost)) {
            "ws"
        } else {
            "wss"
        }
        val candidate = rawPath?.trim()?.takeIf { it.isNotBlank() } ?: "/ws"
        return when {
            candidate.startsWith("wss://") || candidate.startsWith("ws://") ||
                candidate.startsWith("https://") || candidate.startsWith("http://") -> {
                val targetUri = runCatching { URI(candidate) }.getOrNull() ?: return null
                val targetHost = targetUri.host?.lowercase(Locale.US) ?: return null
                val targetScheme = targetUri.scheme?.lowercase(Locale.US) ?: return null
                if (targetHost != baseHost) return null
                val normalizedScheme = when (targetScheme) {
                    "wss", "https" -> "wss"
                    "ws", "http" -> if (isLoopbackHost(targetHost)) "ws" else return null
                    else -> return null
                }
                val path = targetUri.rawPath?.takeIf { it.isNotBlank() } ?: "/ws"
                val portSuffix = if (targetUri.port != -1) ":${targetUri.port}" else ""
                "$normalizedScheme://$targetHost$portSuffix$path"
            }
            candidate.startsWith("//") -> null
            else -> {
                val path = if (candidate.startsWith("/")) candidate else "/$candidate"
                if (path.contains("..") || path.contains("\\")) return null
                "$expectedWsScheme://$baseAuthority$path"
            }
        }
    }

    internal fun resolveSafeRelativePath(rawPath: String?, fallback: String): String {
        val candidate = rawPath?.trim()?.takeIf { it.isNotBlank() } ?: return fallback
        if (candidate.startsWith("//") || candidate.contains("://") || candidate.contains("..") || candidate.contains("\\")) {
            return fallback
        }
        return if (candidate.startsWith("/")) candidate else "/$candidate"
    }

    val isConfigured: Boolean
        get() = isSafeBaseUrl(baseUrl)

    val wsUrl: String?
        get() = resolveSafeWsUrl(baseUrl, cachedSpec?.wsPath)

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

    private suspend fun executeAuthenticated(
        method: String,
        path: String,
        body: JSONObject? = null,
    ): String {
        if (!isConfigured) {
            throw IllegalStateException("BACKEND_API_URL is not configured in AI Studio Secrets.")
        }
        suspend fun runOnce(token: String): Response {
            val reqBody = body?.toString()?.toRequestBody(jsonMediaType)
            val builder = Request.Builder()
                .url("$baseUrl$path")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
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

        val token = getFreshFirebaseIdToken(forceRefresh = false)
            ?: throw HttpAuthException(401, "Please sign in with Google first.")
        runOnce(token).use { res ->
            if (res.code == 401) {
                val refreshed = getFreshFirebaseIdToken(forceRefresh = true)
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
            if (res.code == 403) {
                throw HttpAuthException(403, "Access denied.")
            }
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw IllegalStateException("HTTP ${res.code}: ${raw.ifBlank { res.message }}")
            }
            return raw
        }
    }

    suspend fun pingHealth(): Result<JSONObject> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.failure(IllegalStateException("Set BACKEND_API_URL in AI Studio Secrets."))
        }
        runCatching {
            val req = Request.Builder()
                .url("$baseUrl/api/health")
                .header("Accept", "application/json")
                .get()
                .build()
            http.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("HTTP ${res.code}: ${raw.ifBlank { res.message }}")
                if (raw.isBlank()) JSONObject().put("ok", true) else JSONObject(raw)
            }
        }
    }

    /**
     * Fetches the public API contract via `specPath` returned by `/api/health`
     * (falling back to `/api/spec`). Requires no Bearer token and exposes no secrets.
     */
    suspend fun fetchApiSpec(): Result<RemoteApiSpec> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.failure(IllegalStateException("Set BACKEND_API_URL in AI Studio Secrets."))
        }
        runCatching {
            val health = pingHealth().getOrNull()
            val specPath = resolveSafeRelativePath(
                health?.optNullableString("specPath") ?: health?.optNullableString("spec_path"),
                "/api/spec",
            )
            val req = Request.Builder()
                .url("$baseUrl$specPath")
                .header("Accept", "application/json")
                .get()
                .build()
            val specJson = http.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("HTTP ${res.code}: ${raw.ifBlank { res.message }}")
                JSONObject(raw)
            }
            val parsed = parseApiSpec(specJson, health)
            cachedSpec = parsed
            parsed
        }
    }

    private fun parseApiSpec(json: JSONObject, health: JSONObject?): RemoteApiSpec {
        val appObj = json.optJSONObject("app")
        val version = json.optNullableString("version")
            ?: appObj?.optNullableString("version")
            ?: health?.optNullableString("version")
        val codename = json.optNullableString("codename")
            ?: appObj?.optNullableString("codename")
            ?: health?.optNullableString("codename")

        val wsObj = json.optJSONObject("websocket") ?: json.optJSONObject("ws")
        val wsPath = json.optNullableString("wsPath")
            ?: wsObj?.optNullableString("path")
            ?: wsObj?.optNullableString("wsPath")
            ?: health?.optNullableString("wsPath")
            ?: "/ws"

        val uploadsObj = json.optJSONObject("uploads") ?: json.optJSONObject("photos")
        val maxPhotoBytes = when {
            json.has("maxPhotoBytes") -> json.optLong("maxPhotoBytes", 0L).takeIf { it > 0L }
            uploadsObj != null && uploadsObj.has("maxPhotoBytes") -> uploadsObj.optLong("maxPhotoBytes", 0L).takeIf { it > 0L }
            uploadsObj != null && uploadsObj.has("maxBytes") -> uploadsObj.optLong("maxBytes", 0L).takeIf { it > 0L }
            health != null && health.has("maxPhotoBytes") -> health.optLong("maxPhotoBytes", 0L).takeIf { it > 0L }
            else -> null
        }

        val endpointsNode = json.opt("endpoints") ?: json.opt("rest") ?: json.opt("routes")
        val endpointCount = when (endpointsNode) {
            is JSONArray -> endpointsNode.length()
            is JSONObject -> endpointsNode.length()
            else -> 0
        }

        val writableTables = mutableSetOf<String>()
        val serverOnlyTables = mutableSetOf<String>()
        when (val tablesNode = json.opt("tables")) {
            is JSONObject -> {
                tablesNode.optJSONArray("writable").toStringList().forEach { writableTables.add(it) }
                tablesNode.optJSONArray("serverOnly").toStringList().forEach { serverOnlyTables.add(it) }
                tablesNode.optJSONArray("server_only").toStringList().forEach { serverOnlyTables.add(it) }
                tablesNode.optJSONArray("readOnly").toStringList().forEach { serverOnlyTables.add(it) }
                tablesNode.optJSONArray("read_only").toStringList().forEach { serverOnlyTables.add(it) }
            }
            is JSONArray -> {
                for (i in 0 until tablesNode.length()) {
                    val elem = tablesNode.opt(i)
                    if (elem is JSONObject) {
                        val name = elem.optString("name").ifBlank { elem.optString("table") }
                        if (name.isNotBlank()) {
                            val writable = elem.optBoolean("writable", !elem.optBoolean("serverOnly", false))
                            if (writable) writableTables.add(name) else serverOnlyTables.add(name)
                        }
                    } else if (elem is String && elem.isNotBlank()) {
                        writableTables.add(elem)
                    }
                }
            }
        }
        json.optJSONArray("writableTables").toStringList().forEach { writableTables.add(it) }
        json.optJSONArray("serverOnlyTables").toStringList().forEach { serverOnlyTables.add(it) }

        val rpcs = mutableSetOf<String>()
        when (val rpcsNode = json.opt("rpcs")) {
            is JSONArray -> {
                for (i in 0 until rpcsNode.length()) {
                    val elem = rpcsNode.opt(i)
                    if (elem is String && elem.isNotBlank()) rpcs.add(elem)
                    else if (elem is JSONObject) {
                        val name = elem.optString("name").ifBlank { elem.optString("fn") }
                        if (name.isNotBlank()) rpcs.add(name)
                    }
                }
            }
            is JSONObject -> {
                val keys = rpcsNode.keys()
                while (keys.hasNext()) rpcs.add(keys.next())
            }
        }

        val radioCategories = (json.optJSONArray("radioCategories") ?: json.optJSONArray("radio_categories")).toStringList()

        val flags = mutableMapOf<String, Boolean>()
        (json.optJSONObject("features") ?: json.optJSONObject("featureFlags"))?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                flags[k] = obj.optBoolean(k, false)
            }
        }

        return RemoteApiSpec(
            version = version,
            codename = codename,
            wsPath = wsPath,
            maxPhotoBytes = maxPhotoBytes,
            endpointCount = endpointCount,
            writableTables = writableTables,
            serverOnlyTables = serverOnlyTables,
            rpcs = rpcs,
            radioCategories = radioCategories,
            featureFlags = flags,
        )
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() && s != "null" } }
    }

    suspend fun fetchMe(): Result<RemoteMe> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = executeAuthenticated("GET", "/api/me")
            val json = JSONObject(raw)
            parseMe(json) ?: error("Invalid /api/me response")
        }
    }

    suspend fun sendHeartbeat(): Result<Unit> = runApi {
        executeAuthenticated("POST", "/api/heartbeat", JSONObject())
    }

    suspend fun pullRoomSnapshot(): Result<RemoteRoomSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = executeAuthenticated("GET", "/api/room/snapshot")
            val json = if (raw.isBlank()) JSONObject() else JSONObject(raw)
            parseSnapshot(json)
        }
    }

    internal fun isAuthorizedMe(me: RemoteMe?, expectedFirebaseUid: String): Boolean {
        if (me == null) return false
        if (expectedFirebaseUid.isBlank()) return false
        if (!me.approved) return false
        if (!me.firebaseUid.isNullOrBlank() && me.firebaseUid != expectedFirebaseUid) return false
        return true
    }

    suspend fun verifyAuthorizedUser(expectedFirebaseUid: String): Result<RemoteMe> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.failure(HttpAuthException(403, "Access denied."))
        }
        val meResult = fetchMe()
        val resolved = if (meResult.isSuccess) {
            meResult
        } else {
            val err = meResult.exceptionOrNull()
            if (err is HttpAuthException) {
                return@withContext Result.failure(err)
            }
            if (err?.message?.startsWith("HTTP 404") == true) {
                pullRoomSnapshot().map { snapshot ->
                    snapshot.me ?: throw HttpAuthException(403, "Access denied.")
                }
            } else {
                return@withContext Result.failure(err ?: HttpAuthException(403, "Access denied."))
            }
        }
        resolved.mapCatching { me ->
            if (!isAuthorizedMe(me, expectedFirebaseUid)) {
                throw HttpAuthException(403, "Access denied.")
            }
            me
        }
    }

    internal fun parseMe(obj: JSONObject?): RemoteMe? {
        if (obj == null) return null
        val uid = obj.optString("userId").ifBlank { obj.optString("id") }
        if (uid.isBlank()) return null
        val approved = obj.opt("approved") == true
        return RemoteMe(
            userId = uid,
            firebaseUid = obj.optNullableString("firebaseUid") ?: obj.optNullableString("firebase_uid"),
            email = obj.optNullableString("email"),
            approved = approved,
        )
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
        queueItems.forEach { q ->
            val qid = q.optString("id")
            if (qid.isNotBlank() && !reactionsMap.containsKey(qid)) {
                q.optJSONObject("reactions")?.let { obj ->
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        tallyReaction(qid, k, obj.optInt(k, 0))
                    }
                }
                q.optJSONArray("reactions")?.toObjectList()?.forEach { r ->
                    tallyReaction(qid, r.optString("emoji"), r.optInt("count", 1))
                }
            }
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

    fun openWebSocket(
        token: String,
        onOpen: () -> Unit,
        onMessage: (String) -> Unit,
        onFailure: (reason: String, httpCode: Int?) -> Unit,
        onClosed: () -> Unit,
    ): WebSocket? {
        val baseWs = wsUrl ?: return null
        val request = Request.Builder()
            .url(baseWs)
            .header("Authorization", "Bearer $token")
            .build()
        return http.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val authFrame = JSONObject()
                        .put("type", "auth")
                        .put("token", token)
                    webSocket.send(authFrame.toString())
                    onOpen()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    onMessage(text)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    onClosed()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    onFailure(t.message ?: response?.message ?: "WebSocket disconnected", response?.code)
                }
            },
        )
    }

    fun sendWsBroadcast(
        webSocket: WebSocket?,
        channel: String,
        event: String,
        payload: JSONObject = JSONObject(),
    ): Boolean {
        val ws = webSocket ?: return false
        val frame = JSONObject()
            .put("type", "room:broadcast")
            .put("channel", channel)
            .put("event", event)
            .put("payload", payload)
            .toString()
        if (frame.toByteArray(Charsets.UTF_8).size > MAX_WS_RELAY_BYTES) return false
        return ws.send(frame)
    }

    fun sendWsBigDick(
        webSocket: WebSocket?,
        payload: JSONObject,
    ): Boolean {
        val ws = webSocket ?: return false
        val frame = JSONObject()
            .put("type", "big_dick")
            .put("payload", payload)
            .toString()
        if (frame.toByteArray(Charsets.UTF_8).size > MAX_WS_RELAY_BYTES) return false
        return ws.send(frame)
    }

    // Generic parameterized DB query & RPC endpoints
    suspend fun dbQuery(
        table: String,
        action: String,
        columns: String? = null,
        values: JSONObject? = null,
        filters: JSONArray? = null,
        orders: JSONArray? = null,
        limit: Int? = null,
        single: Boolean = false,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject()
                .put("table", table)
                .put("action", action)
            if (!columns.isNullOrBlank()) body.put("columns", columns)
            if (values != null) body.put("values", values)
            if (filters != null) body.put("filters", filters)
            if (orders != null) body.put("orders", orders)
            if (limit != null) body.put("limit", limit)
            if (single) body.put("single", true)
            executeAuthenticated("POST", "/api/db/query", body)
        }
    }

    suspend fun dbRpc(fn: String, args: JSONObject? = null): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().put("fn", fn)
            if (args != null) body.put("args", args)
            executeAuthenticated("POST", "/api/db/rpc", body)
        }
    }

    // Dedicated room REST endpoints matching the web server 1:1
    suspend fun patchParty(patch: JSONObject): Result<Unit> = runApi {
        executeAuthenticated("PATCH", "/api/party", patch)
    }

    suspend fun setPartyMode(on: Boolean): Result<Unit> =
        patchParty(JSONObject().put("party_mode", on))

    suspend fun setSharedRadioStation(stationId: String?): Result<Unit> {
        val body = JSONObject()
        if (stationId == null) body.put("radio_station_id", JSONObject.NULL)
        else body.put("radio_station_id", stationId)
        return patchParty(body)
    }

    suspend fun adjustDrinks(delta: Int): Result<Unit> = runApi {
        executeAuthenticated("POST", "/api/drinks/adjust", JSONObject().put("delta", delta))
    }

    suspend fun triggerCheers(): Result<Unit> = runApi {
        executeAuthenticated("POST", "/api/cheers", JSONObject())
    }

    suspend fun startActivity(activityId: String): Result<Unit> = runApi {
        executeAuthenticated("POST", "/api/activity/start", JSONObject().put("activity", activityId))
    }

    suspend fun stopActivity(): Result<Unit> = runApi {
        executeAuthenticated("POST", "/api/activity/stop", JSONObject())
    }

    suspend fun updateProfile(patch: JSONObject): Result<Unit> = runApi {
        executeAuthenticated("PATCH", "/api/profile", patch)
    }

    suspend fun sendChatMessage(body: String): Result<Unit> = runApi {
        executeAuthenticated("POST", "/api/chat", JSONObject().put("body", body.trim()))
    }

    suspend fun addQueueItem(
        title: String,
        url: String,
        playNow: Boolean = false,
        thumbnail: String? = null,
    ): Result<Unit> = runApi {
        val domain = runCatching { URI(url).host?.removePrefix("www.") ?: "link" }.getOrDefault("link")
        val mediaType = when {
            url.contains("youtu") -> "youtube"
            url.contains("vimeo") -> "vimeo"
            url.contains("twitch") -> "twitch"
            url.contains("spotify") -> "spotify"
            else -> "link"
        }
        val body = JSONObject()
            .put("url", url)
            .put("title", title)
            .put("domain", domain)
            .put("media_type", mediaType)
            .put("playNow", playNow)
        if (!thumbnail.isNullOrBlank()) {
            body.put("thumbnail", thumbnail)
        }
        executeAuthenticated("POST", "/api/queue", body)
    }

    suspend fun playQueueItem(remoteQueueId: String): Result<Unit> = runApi {
        executeAuthenticated("POST", "/api/queue/play", JSONObject().put("id", remoteQueueId))
    }

    suspend fun playNextQueueItem(finishedId: String): Result<Unit> = runApi {
        executeAuthenticated("POST", "/api/queue/next", JSONObject().put("finishedId", finishedId))
    }

    suspend fun voteQueueItem(remoteQueueId: String, remoteUserId: String, value: Int): Result<Unit> =
        dbQuery(
            table = "votes",
            action = "upsert",
            values = JSONObject()
                .put("queue_item_id", remoteQueueId)
                .put("user_id", remoteUserId)
                .put("value", value),
        ).map { }

    suspend fun removeQueueItem(remoteQueueId: String, ownerUserId: String? = null): Result<Unit> {
        val filters = JSONArray().put(
            JSONObject().put("column", "id").put("op", "eq").put("value", remoteQueueId)
        )
        if (!ownerUserId.isNullOrBlank()) {
            filters.put(JSONObject().put("column", "added_by").put("op", "eq").put("value", ownerUserId))
        }
        return dbQuery(
            table = "queue_items",
            action = "update",
            values = JSONObject().put("status", "removed"),
            filters = filters,
        ).map { }
    }

    suspend fun sendReaction(remoteQueueId: String, emoji: String): Result<Unit> = runApi {
        executeAuthenticated(
            "POST",
            "/api/reactions",
            JSONObject()
                .put("queue_item_id", remoteQueueId)
                .put("emoji", emoji),
        )
    }

    suspend fun addRecommendation(title: String, note: String? = null): Result<Unit> = runApi {
        val body = JSONObject().put("title", title.trim())
        if (!note.isNullOrBlank()) body.put("note", note.trim())
        executeAuthenticated("POST", "/api/recommendations", body)
    }

    suspend fun toggleRecommendation(
        remoteId: String,
        done: Boolean,
        ownerUserId: String? = null,
    ): Result<Unit> {
        val filters = JSONArray().put(
            JSONObject().put("column", "id").put("op", "eq").put("value", remoteId)
        )
        if (!ownerUserId.isNullOrBlank()) {
            filters.put(JSONObject().put("column", "created_by").put("op", "eq").put("value", ownerUserId))
        }
        return dbQuery(
            table = "recommendations",
            action = "update",
            values = JSONObject().put("done", done),
            filters = filters,
        ).map { }
    }

    suspend fun addCustomStation(name: String, streamUrl: String, categoryId: String): Result<Unit> =
        dbQuery(
            table = "radio_stations",
            action = "insert",
            values = JSONObject()
                .put("name", name.trim())
                .put("stream_url", streamUrl.trim())
                .put("category", categoryId),
        ).map { }

    suspend fun rumbleTick(start: Boolean = false): Result<Unit> = runApi {
        executeAuthenticated("POST", "/api/rumble/tick", JSONObject().put("start", start))
    }

    suspend fun rumbleBet(corner: String, amount: Int): Result<Unit> = runApi {
        executeAuthenticated(
            "POST",
            "/api/rumble/bet",
            JSONObject().put("corner", corner).put("amount", amount),
        )
    }

    suspend fun rumbleAction(kind: String, extras: JSONObject = JSONObject()): Result<Unit> = runApi {
        extras.put("kind", kind)
        executeAuthenticated("POST", "/api/rumble/action", extras)
    }

    suspend fun fetchLinkMeta(url: String): Result<JSONObject> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = executeAuthenticated("POST", "/api/link-meta", JSONObject().put("url", url))
            if (raw.isBlank()) JSONObject() else JSONObject(raw)
        }
    }

    suspend fun searchYouTube(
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
        try {
            val raw = executeAuthenticated(
                "GET",
                "/api/youtube/search?q=$encoded&limit=$safeLimit&suggestLimit=$safeSuggestLimit",
            )
            Result.success(OmnibarSearchEngine.parseBackendResponse(raw))
        } catch (authErr: HttpAuthException) {
            Result.failure(authErr)
        } catch (err: Exception) {
            if (err.message?.startsWith("HTTP 404") == true) {
                runCatching {
                    val suggestions = if (safeSuggestLimit > 0) {
                        fetchDirectYouTubeSuggestions(encoded, safeSuggestLimit)
                    } else {
                        emptyList()
                    }
                    val videos = fetchDirectYouTubeVideos(clean, safeLimit)
                    YouTubeOmnibarResult(query = clean, suggestions = suggestions, videos = videos)
                }
            } else {
                Result.failure(err)
            }
        }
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

    suspend fun registerFcmToken(token: String): Result<Unit> = runApi {
        executeAuthenticated(
            "POST",
            "/api/push/register",
            JSONObject()
                .put("token", token)
                .put("platform", "android"),
        )
    }

    private suspend fun runApi(block: suspend () -> String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            block()
            Unit
        }
    }

    private fun JSONArray?.toObjectList(): List<JSONObject> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optJSONObject(it) }
    }

    private fun JSONObject.optNullableString(key: String): String? =
        optString(key).takeIf { it.isNotBlank() && it != "null" }
}
