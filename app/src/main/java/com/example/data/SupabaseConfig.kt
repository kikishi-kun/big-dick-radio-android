package com.example.data

import android.content.Context
import com.example.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI
import java.util.Locale

object SupabaseConfig {
    const val DEFAULT_SUPABASE_URL = "https://kcnmrfoaaczmjvrfbiul.supabase.co"
    const val DEFAULT_SUPABASE_PUBLISHABLE_KEY = "sb_publishable_kfqtRaNNKZrKqTopDPMbaQ_uGtaFJno"
    const val OAUTH_REDIRECT_URI = "bigdickradio://auth/callback"

    private const val PREFS_NAME = "bbc_radio2_supabase_config"
    private const val KEY_SYNCED_WEB_URL = "synced_web_url"

    private val _syncedWebUrlFlow = MutableStateFlow<String?>(null)
    val syncedWebUrlFlow: StateFlow<String?> = _syncedWebUrlFlow.asStateFlow()

    val supabaseUrl: String
        get() {
            val raw = runCatching { BuildConfig.SUPABASE_URL }.getOrDefault("").trim().trimEnd('/')
            return if (isSafeBaseUrl(raw)) raw else DEFAULT_SUPABASE_URL
        }

    val supabaseKey: String
        get() {
            val raw = runCatching { BuildConfig.SUPABASE_PUBLISHABLE_KEY }.getOrDefault("").trim()
            return if (isPlaceholderValue(raw)) DEFAULT_SUPABASE_PUBLISHABLE_KEY else raw
        }

    private fun isPlaceholderValue(raw: String): Boolean {
        if (raw.isBlank()) return true
        val upper = raw.uppercase(Locale.US)
        return upper.startsWith("YOUR_") || upper.startsWith("MY_") || upper.contains("PLACEHOLDER")
    }

    val supabaseHost: String
        get() = runCatching { URI(supabaseUrl).host }.getOrNull().orEmpty().ifBlank { supabaseUrl }

    val fallbackWebUrl: String?
        get() {
            val raw = runCatching { BuildConfig.WEB_APP_URL }.getOrDefault("")
            return normalizeWebUrl(raw)
        }

    val isConfigured: Boolean
        get() = isSafeBaseUrl(supabaseUrl) && supabaseKey.isNotBlank()

    private fun isLoopbackHost(host: String): Boolean {
        val normalized = host.lowercase(Locale.US)
        return normalized == "localhost" || normalized == "127.0.0.1" || normalized == "10.0.2.2"
    }

    internal fun isSafeBaseUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (isPlaceholderValue(trimmed) || trimmed.contains("placeholder.supabase.co")) {
            return false
        }
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        if (uri.rawUserInfo != null) return false
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return false
        return scheme == "https" || (scheme == "http" && isLoopbackHost(host))
    }

    fun normalizeWebUrl(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim()?.takeIf { it.isNotBlank() && it != "null" } ?: return null
        val cleaned = trimmed.trimEnd('/')
        if (cleaned.length > 500) return null
        return if (isSafeBaseUrl(cleaned)) cleaned else null
    }

    fun getSyncedWebUrl(context: Context): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = normalizeWebUrl(prefs.getString(KEY_SYNCED_WEB_URL, null))
        val resolved = stored ?: fallbackWebUrl
        if (_syncedWebUrlFlow.value != resolved) {
            _syncedWebUrlFlow.value = resolved
        }
        return resolved
    }

    fun updateSyncedWebUrl(context: Context, rawUrl: String?): String? {
        val normalized = normalizeWebUrl(rawUrl)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            if (normalized != null) putString(KEY_SYNCED_WEB_URL, normalized)
            else remove(KEY_SYNCED_WEB_URL)
        }.apply()
        val effective = normalized ?: fallbackWebUrl
        _syncedWebUrlFlow.value = effective
        return effective
    }

    fun clearSyncedWebUrl(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_SYNCED_WEB_URL).apply()
        _syncedWebUrlFlow.value = fallbackWebUrl
    }
}
