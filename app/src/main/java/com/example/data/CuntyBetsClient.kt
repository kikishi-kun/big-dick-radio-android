package com.example.data

import android.content.Context
import com.example.auth.SupabaseAuthManager
import com.example.update.AppUpdateClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject

data class CuntyBetsFetchResult(
    val payload: CuntyBetsStatePayload,
    val isReadOnlyFallback: Boolean = false,
)

data class PlaceBetResponse(
    val lockedOdds: Double,
    val amountCents: Int,
    val balanceCents: Int,
)

/**
 * Network client for CuntyBets sportsbook actions via the Together On Air web server
 * `/api/cuntybets` endpoints, with read-only Supabase PostgREST + ESPN scoreboard fallback
 * and allowlisted team logo fetching.
 */
object CuntyBetsClient {
    private const val ESPN_SOCCER_BASE = "https://site.api.espn.com/apis/site/v2/sports/soccer"
    private const val MAX_LOGO_BYTES = 256 * 1024
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun resolveBaseUrl(context: Context): String =
        SupabaseConfig.getSyncedWebUrl(context) ?: AppUpdateClient.DEFAULT_UPDATE_BASE_URL

    suspend fun fetchState(
        context: Context,
        force: Boolean = false,
    ): Result<CuntyBetsFetchResult> = withContext(Dispatchers.IO) {
        val primary = try {
            val baseUrl = resolveBaseUrl(context)
            val path = "/api/cuntybets/state?force=${if (force) "1" else "0"}"
            val raw = executeWebApi(context, baseUrl, "GET", path, jsonBody = null)
            val payload = CuntyBetsEngine.parseStatePayload(JSONObject(raw))
            return@withContext Result.success(
                CuntyBetsFetchResult(payload = payload, isReadOnlyFallback = false)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpAuthException) {
            return@withContext Result.failure(e)
        } catch (e: Exception) {
            e
        }

        // Fall back to read-only Supabase PostgREST tables + direct public ESPN scoreboards.
        try {
            val fallback = fetchDirectReadOnlyFallback(context)
            if (fallback != null) {
                Result.success(fallback)
            } else {
                Result.failure(primary)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpAuthException) {
            Result.failure(e)
        } catch (_: Exception) {
            Result.failure(primary)
        }
    }

    suspend fun placeBet(
        context: Context,
        matchId: String,
        pick: BetPick,
        amountCents: Int,
        allIn: Boolean,
    ): Result<PlaceBetResponse> = withContext(Dispatchers.IO) {
        try {
            val baseUrl = resolveBaseUrl(context)
            val body = JSONObject()
                .put("matchId", matchId)
                .put("pick", pick.wireValue)
                .put("amountCents", amountCents)
                .put("allIn", allIn)
            val raw = executeWebApi(context, baseUrl, "POST", "/api/cuntybets/bet", body)
            val json = JSONObject(raw.ifBlank { "{}" })
            Result.success(
                PlaceBetResponse(
                    lockedOdds = json.optDouble("lockedOdds", 1.0),
                    amountCents = json.optInt("amountCents", amountCents),
                    balanceCents = json.optInt("balanceCents", 0),
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun cancelBet(
        context: Context,
        matchId: String,
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val baseUrl = resolveBaseUrl(context)
            val body = JSONObject().put("matchId", matchId)
            val raw = executeWebApi(context, baseUrl, "POST", "/api/cuntybets/cancel", body)
            val json = JSONObject(raw.ifBlank { "{}" })
            Result.success(json.optInt("refundedCents", 0))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun claimBailout(context: Context): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val baseUrl = resolveBaseUrl(context)
            val raw = executeWebApi(context, baseUrl, "POST", "/api/cuntybets/bailout", JSONObject())
            val json = JSONObject(raw.ifBlank { "{}" })
            Result.success(json.optInt("balanceCents", CuntyBetsEngine.BAILOUT_CENTS))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun postShout(context: Context, shoutId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val baseUrl = resolveBaseUrl(context)
            val body = JSONObject().put("shoutId", shoutId)
            executeWebApi(context, baseUrl, "POST", "/api/cuntybets/shout", body)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Downloads team crest bytes strictly from allowlisted ESPN CDN hosts with no auth headers. */
    suspend fun fetchTeamLogoBytes(url: String): ByteArray? = withContext(Dispatchers.IO) {
        if (!CuntyBetsEngine.isSafeTeamLogoUrl(url)) return@withContext null
        val req = Request.Builder().url(url.trim()).get().build()
        runCatching {
            SupabaseClient.http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val bytes = res.body?.bytes() ?: return@use null
                if (bytes.isEmpty() || bytes.size > MAX_LOGO_BYTES) null else bytes
            }
        }.getOrNull()
    }

    private suspend fun fetchDirectReadOnlyFallback(context: Context): CuntyBetsFetchResult? = coroutineScope {
        val tablesDef = async {
            try {
                Result.success(SupabaseClient.fetchCuntyBetsTables(context))
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpAuthException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        val leagueDefs = CuntyLeagueId.entries.map { league ->
            async {
                val url = "$ESPN_SOCCER_BASE/${league.id}/scoreboard?limit=50"
                val raw = fetchPublicEspnScoreboard(url)
                if (raw != null) {
                    val matches = CuntyBetsEngine.parseEspnScoreboard(raw, league)
                    matches to LeagueFeedStatus(league = league, live = true, count = matches.size)
                } else {
                    emptyList<SoccerMatch>() to LeagueFeedStatus(
                        league = league,
                        live = false,
                        count = 0,
                        error = "Couldn't reach ESPN feed for ${league.shortName}.",
                    )
                }
            }
        }

        val tablesResult = tablesDef.await()
        val leagueResults = leagueDefs.map { it.await() }
        val allMatches = CuntyBetsEngine.sortMatches(leagueResults.flatMap { it.first })
        val feeds = leagueResults.map { it.second }
        val anyEspnOk = feeds.any { it.live }
        val tablesOk = tablesResult.isSuccess

        if (!anyEspnOk && !tablesOk) {
            return@coroutineScope null
        }

        val (wallets, bets, events) = tablesResult.getOrDefault(Triple(emptyList(), emptyList(), emptyList()))
        CuntyBetsFetchResult(
            payload = CuntyBetsStatePayload(
                updatedAt = CuntyBetsEngine.nowIsoTimestamp(),
                matches = allMatches,
                feeds = feeds,
                wallets = wallets,
                bets = bets,
                events = events,
            ),
            isReadOnlyFallback = true,
        )
    }

    private fun fetchPublicEspnScoreboard(url: String): JSONObject? {
        if (!url.startsWith("$ESPN_SOCCER_BASE/")) return null
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "Mozilla/5.0 (compatible; BigDickRadio-CuntyBets-Android/1.0)")
            .get()
            .build()
        return runCatching {
            SupabaseClient.http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val raw = res.body?.string().orEmpty()
                if (raw.isBlank()) null else JSONObject(raw)
            }
        }.getOrNull()
    }

    private suspend fun executeWebApi(
        context: Context,
        baseUrl: String,
        method: String,
        pathWithQuery: String,
        jsonBody: JSONObject?,
    ): String {
        if (!SupabaseConfig.isSafeBaseUrl(baseUrl)) {
            throw IllegalStateException("Web app URL is not safely configured.")
        }

        fun runOnce(token: String): Response {
            val builder = Request.Builder()
                .url("${baseUrl.trimEnd('/')}$pathWithQuery")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
            if (method == "POST") {
                val payload = (jsonBody ?: JSONObject()).toString()
                builder.header("Content-Type", "application/json")
                builder.post(payload.toRequestBody(jsonMediaType))
            } else {
                builder.get()
            }
            return SupabaseClient.http.newCall(builder.build()).execute()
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
                        throw HttpAuthException(retryRes.code, extractServerError(retryBody, "Access denied."))
                    }
                    if (!retryRes.isSuccessful) {
                        throw IllegalStateException(extractServerError(retryBody, "HTTP ${retryRes.code}: ${retryRes.message}"))
                    }
                    return retryBody
                }
            }
            val raw = res.body?.string().orEmpty()
            if (res.code == 403) {
                throw HttpAuthException(403, extractServerError(raw, "Access denied."))
            }
            if (!res.isSuccessful) {
                throw IllegalStateException(extractServerError(raw, "HTTP ${res.code}: ${res.message}"))
            }
            return raw
        }
    }

    internal fun extractServerError(rawBody: String, fallback: String): String {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return fallback
        val parsed = runCatching {
            JSONObject(trimmed).optString("error").takeIf { it.isNotBlank() && it != "null" }
        }.getOrNull()
        return parsed ?: fallback
    }
}
