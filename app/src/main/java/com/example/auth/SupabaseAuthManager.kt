package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.util.Log
import com.example.data.SupabaseConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

data class AuthenticatedUser(
    val uid: String,
    val displayName: String,
    val email: String,
)

sealed interface OAuthCallbackEvent {
    data class Success(val user: AuthenticatedUser) : OAuthCallbackEvent
    data class Error(val message: String) : OAuthCallbackEvent
    data object Cancelled : OAuthCallbackEvent
}

internal data class ParsedOAuthCallback(
    val code: String? = null,
    val error: String? = null,
)

/**
 * Manages Supabase Auth Google OAuth using PKCE + Chrome Custom Tabs + deep link
 * (`bigdickradio://auth/callback`) with Keystore-encrypted session storage and
 * Mutex-guarded single-flight token refresh.
 */
object SupabaseAuthManager {
    private const val TAG = "SupabaseAuth"
    private const val EXTRA_CUSTOM_TABS_SESSION = "android.support.customtabs.extra.SESSION"
    private const val EXTRA_CUSTOM_TABS_TOOLBAR_COLOR = "android.support.customtabs.extra.TOOLBAR_COLOR"
    private const val EXTRA_CUSTOM_TABS_TITLE_VISIBILITY = "android.support.customtabs.extra.TITLE_VISIBILITY"
    private const val DARK_TOOLBAR_COLOR = 0xFF0E1117.toInt()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val refreshMutex = Mutex()
    private val authScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var initialized = false

    private val _sessionFlow = MutableStateFlow<SupabaseSession?>(null)
    val sessionFlow: StateFlow<SupabaseSession?> = _sessionFlow.asStateFlow()

    private val _isExchangingCode = MutableStateFlow(false)
    val isExchangingCode: StateFlow<Boolean> = _isExchangingCode.asStateFlow()

    private val _oauthEvents = MutableSharedFlow<OAuthCallbackEvent>(extraBufferCapacity = 4)
    val oauthEvents: SharedFlow<OAuthCallbackEvent> = _oauthEvents.asSharedFlow()

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            _sessionFlow.value = SupabaseSessionStore.loadSession(context)
            initialized = true
        }
    }

    fun currentSession(context: Context): SupabaseSession? {
        ensureInitialized(context)
        return _sessionFlow.value ?: SupabaseSessionStore.loadSession(context)?.also {
            _sessionFlow.value = it
        }
    }

    internal fun generateCodeVerifier(): String {
        val bytes = ByteArray(64)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    internal fun computeCodeChallengeS256(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    internal fun buildGoogleAuthorizeUrl(
        supabaseUrl: String,
        codeChallenge: String,
        redirectUri: String = SupabaseConfig.OAUTH_REDIRECT_URI,
    ): String {
        val base = supabaseUrl.trim().trimEnd('/')
        val encRedirect = URLEncoder.encode(redirectUri, "UTF-8")
        val encChallenge = URLEncoder.encode(codeChallenge, "UTF-8")
        return "$base/auth/v1/authorize" +
            "?provider=google" +
            "&redirect_to=$encRedirect" +
            "&code_challenge=$encChallenge" +
            "&code_challenge_method=S256" +
            "&prompt=select_account"
    }

    internal fun parseOAuthCallbackUri(uri: Uri?): ParsedOAuthCallback? {
        if (uri == null) return null
        if (!uri.scheme.equals("bigdickradio", ignoreCase = true)) return null
        if (!uri.host.equals("auth", ignoreCase = true)) return null
        val path = uri.path.orEmpty()
        if (!path.startsWith("/callback")) return null

        val queryError = uri.getQueryParameter("error_description")
            ?.takeIf { it.isNotBlank() }
            ?: uri.getQueryParameter("error")?.takeIf { it.isNotBlank() }
        if (queryError != null) {
            return ParsedOAuthCallback(error = queryError)
        }

        val fragmentMap = parseFormParams(uri.fragment)
        val fragmentError = fragmentMap["error_description"]?.takeIf { it.isNotBlank() }
            ?: fragmentMap["error"]?.takeIf { it.isNotBlank() }
        if (fragmentError != null) {
            return ParsedOAuthCallback(error = fragmentError)
        }

        val code = uri.getQueryParameter("code")?.takeIf { it.isNotBlank() }
            ?: fragmentMap["code"]?.takeIf { it.isNotBlank() }
        if (code != null) {
            return ParsedOAuthCallback(code = code)
        }

        return ParsedOAuthCallback(error = "Missing authorization code.")
    }

    private fun parseFormParams(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        val out = mutableMapOf<String, String>()
        raw.split("&").forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = runCatching { URLDecoder.decode(pair.substring(0, idx), "UTF-8") }.getOrNull()
                val value = runCatching { URLDecoder.decode(pair.substring(idx + 1), "UTF-8") }.getOrNull()
                if (!key.isNullOrBlank() && value != null) {
                    out[key] = value
                }
            }
        }
        return out
    }

    fun launchGoogleSignIn(context: Context): Result<Unit> {
        if (!SupabaseConfig.isConfigured) {
            return Result.failure(IllegalStateException("Supabase is not configured."))
        }
        return runCatching {
            ensureInitialized(context)
            val verifier = generateCodeVerifier()
            val challenge = computeCodeChallengeS256(verifier)
            SupabaseSessionStore.savePendingPkceVerifier(context, verifier)
            val authorizeUrl = buildGoogleAuthorizeUrl(
                supabaseUrl = SupabaseConfig.supabaseUrl,
                codeChallenge = challenge,
            )
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(authorizeUrl)).apply {
                putExtras(Bundle().apply { putBinder(EXTRA_CUSTOM_TABS_SESSION, null) })
                putExtra(EXTRA_CUSTOM_TABS_TOOLBAR_COLOR, DARK_TOOLBAR_COLOR)
                putExtra(EXTRA_CUSTOM_TABS_TITLE_VISIBILITY, 1)
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)
        }
    }

    fun handleAuthCallbackUri(context: Context, uri: Uri?): Boolean {
        val parsed = parseOAuthCallbackUri(uri) ?: return false
        val appCtx = context.applicationContext
        ensureInitialized(appCtx)

        if (parsed.error != null) {
            SupabaseSessionStore.clearPendingPkceVerifier(appCtx)
            _oauthEvents.tryEmit(OAuthCallbackEvent.Error(parsed.error))
            return true
        }

        val code = parsed.code ?: return false
        _isExchangingCode.value = true
        authScope.launch {
            try {
                val verifier = SupabaseSessionStore.consumePendingPkceVerifier(appCtx)
                if (verifier.isNullOrBlank()) {
                    _oauthEvents.tryEmit(OAuthCallbackEvent.Error("Sign-in session expired. Please try again."))
                    return@launch
                }
                exchangePkceCode(appCtx, code, verifier).fold(
                    onSuccess = { session ->
                        SupabaseSessionStore.saveSession(appCtx, session)
                        _sessionFlow.value = session
                        _oauthEvents.tryEmit(OAuthCallbackEvent.Success(session.toAuthenticatedUser()))
                    },
                    onFailure = { err ->
                        if (err is CancellationException) throw err
                        Log.e(TAG, "PKCE code exchange failed", err)
                        clearLocalSession(appCtx)
                        _oauthEvents.tryEmit(OAuthCallbackEvent.Error(err.message ?: "Sign-in failed."))
                    },
                )
            } finally {
                _isExchangingCode.value = false
            }
        }
        return true
    }

    private suspend fun exchangePkceCode(
        context: Context,
        authCode: String,
        codeVerifier: String,
    ): Result<SupabaseSession> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject()
                .put("auth_code", authCode)
                .put("code_verifier", codeVerifier)
                .toString()
            // NOTE: sb_publishable_* keys are NOT JWTs — send only `apikey`, never Authorization: Bearer.
            val req = Request.Builder()
                .url("${SupabaseConfig.supabaseUrl}/auth/v1/token?grant_type=pkce")
                .header("apikey", SupabaseConfig.supabaseKey)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .post(body.toRequestBody(jsonMediaType))
                .build()
            http.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    error("HTTP ${res.code}: ${extractErrorMessage(raw, res.message)}")
                }
                val session = parseTokenResponse(JSONObject(raw), previous = null)
                    ?: error("Sign-in response missing valid Google session.")
                session
            }
        }
    }

    suspend fun getFreshAccessToken(
        context: Context,
        forceRefresh: Boolean = false,
    ): String? {
        val appCtx = context.applicationContext
        ensureInitialized(appCtx)
        return refreshMutex.withLock {
            val current = _sessionFlow.value ?: SupabaseSessionStore.loadSession(appCtx)?.also {
                _sessionFlow.value = it
            } ?: return@withLock null

            if (!forceRefresh && !current.isExpiringSoon()) {
                return@withLock current.accessToken
            }

            withContext(Dispatchers.IO) {
                try {
                    val body = JSONObject()
                        .put("refresh_token", current.refreshToken)
                        .toString()
                    val req = Request.Builder()
                        .url("${SupabaseConfig.supabaseUrl}/auth/v1/token?grant_type=refresh_token")
                        .header("apikey", SupabaseConfig.supabaseKey)
                        .header("Accept", "application/json")
                        .header("Content-Type", "application/json")
                        .post(body.toRequestBody(jsonMediaType))
                        .build()
                    http.newCall(req).execute().use { res ->
                        val raw = res.body?.string().orEmpty()
                        when {
                            res.isSuccessful -> {
                                val refreshed = parseTokenResponse(JSONObject(raw), previous = current)
                                    ?: return@use null
                                SupabaseSessionStore.saveSession(appCtx, refreshed)
                                _sessionFlow.value = refreshed
                                refreshed.accessToken
                            }
                            res.code == 400 || res.code == 401 -> {
                                Log.w(TAG, "Refresh token rejected (HTTP ${res.code}); clearing session.")
                                clearLocalSession(appCtx)
                                null
                            }
                            else -> {
                                Log.w(TAG, "Token refresh transient failure: HTTP ${res.code}")
                                null
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Token refresh network error: ${e.message}")
                    null
                }
            }
        }
    }

    suspend fun fetchAuthUser(accessToken: String): Result<AuthenticatedUser> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${SupabaseConfig.supabaseUrl}/auth/v1/user")
                .header("apikey", SupabaseConfig.supabaseKey)
                .header("Authorization", "Bearer $accessToken")
                .header("Accept", "application/json")
                .get()
                .build()
            http.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    error("HTTP ${res.code}: ${extractErrorMessage(raw, res.message)}")
                }
                val userObj = JSONObject(raw)
                if (!isValidConfirmedGoogleUser(userObj)) {
                    error("Only confirmed Google accounts are allowed.")
                }
                userObj.toAuthenticatedUser() ?: error("Invalid user payload.")
            }
        }
    }

    fun signOut(context: Context, onComplete: () -> Unit = {}) {
        val appCtx = context.applicationContext
        ensureInitialized(appCtx)
        val tokenToRevoke = _sessionFlow.value?.accessToken ?: SupabaseSessionStore.loadSession(appCtx)?.accessToken
        clearLocalSession(appCtx)
        authScope.launch {
            if (!tokenToRevoke.isNullOrBlank() && SupabaseConfig.isConfigured) {
                runCatching {
                    val req = Request.Builder()
                        .url("${SupabaseConfig.supabaseUrl}/auth/v1/logout")
                        .header("apikey", SupabaseConfig.supabaseKey)
                        .header("Authorization", "Bearer $tokenToRevoke")
                        .post("{}".toRequestBody(jsonMediaType))
                        .build()
                    http.newCall(req).execute().close()
                }
            }
            withContext(Dispatchers.Main) {
                onComplete()
            }
        }
    }

    private fun clearLocalSession(context: Context) {
        SupabaseSessionStore.clearPendingPkceVerifier(context)
        SupabaseSessionStore.clearSession(context)
        _isExchangingCode.value = false
        _sessionFlow.value = null
    }

    internal fun isValidConfirmedGoogleUser(userObj: JSONObject): Boolean {
        val id = userObj.optString("id").takeIf { it.isNotBlank() && it != "null" } ?: return false
        if (id.isBlank()) return false
        val email = userObj.optString("email").takeIf { it.isNotBlank() && it != "null" } ?: return false
        val emailConfirmedAt = userObj.optString("email_confirmed_at").takeIf { it.isNotBlank() && it != "null" }
            ?: return false
        if (email.isBlank() || emailConfirmedAt.isBlank()) return false

        val appMeta = userObj.optJSONObject("app_metadata")
        if (appMeta?.optString("provider").equals("google", ignoreCase = true)) {
            return true
        }
        val providers = appMeta?.optJSONArray("providers")
        if (providers != null) {
            for (i in 0 until providers.length()) {
                if (providers.optString(i).equals("google", ignoreCase = true)) return true
            }
        }
        val identities = userObj.optJSONArray("identities")
        if (identities != null) {
            for (i in 0 until identities.length()) {
                if (identities.optJSONObject(i)?.optString("provider").equals("google", ignoreCase = true)) {
                    return true
                }
            }
        }
        return false
    }

    private fun JSONObject.toAuthenticatedUser(): AuthenticatedUser? {
        val id = optString("id").takeIf { it.isNotBlank() && it != "null" } ?: return null
        val email = optString("email").takeIf { it != "null" }.orEmpty()
        val meta = optJSONObject("user_metadata")
        val displayName = meta?.optString("full_name")?.takeIf { it.isNotBlank() && it != "null" }
            ?: meta?.optString("name")?.takeIf { it.isNotBlank() && it != "null" }
            ?: email.substringBefore("@").takeIf { it.isNotBlank() }
            ?: "Room member"
        return AuthenticatedUser(uid = id, displayName = displayName, email = email)
    }

    private fun parseTokenResponse(obj: JSONObject, previous: SupabaseSession?): SupabaseSession? {
        val accessToken = obj.optString("access_token").takeIf { it.isNotBlank() && it != "null" } ?: return null
        val refreshToken = obj.optString("refresh_token").takeIf { it.isNotBlank() && it != "null" }
            ?: previous?.refreshToken
            ?: return null
        val nowSec = System.currentTimeMillis() / 1000L
        val expiresAt = when {
            obj.has("expires_at") && obj.optLong("expires_at", 0L) > 0L -> obj.optLong("expires_at")
            obj.has("expires_in") && obj.optLong("expires_in", 0L) > 0L -> nowSec + obj.optLong("expires_in")
            else -> nowSec + 3600L
        }
        val userObj = obj.optJSONObject("user")
        if (userObj != null) {
            if (!isValidConfirmedGoogleUser(userObj)) return null
            val authUser = userObj.toAuthenticatedUser() ?: return null
            return SupabaseSession(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAtEpochSec = expiresAt,
                userId = authUser.uid,
                email = authUser.email,
                displayName = authUser.displayName,
            )
        }
        val prev = previous ?: return null
        return prev.copy(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtEpochSec = expiresAt,
        )
    }

    private fun extractErrorMessage(rawBody: String, fallback: String): String =
        runCatching {
            val obj = JSONObject(rawBody)
            obj.optString("error_description")
                .ifBlank { obj.optString("msg") }
                .ifBlank { obj.optString("message") }
                .ifBlank { obj.optString("error") }
                .ifBlank { fallback }
        }.getOrDefault(fallback.ifBlank { "Auth request failed" })
}
