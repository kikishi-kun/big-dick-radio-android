package com.example.update

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

class AppUpdatePrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadLastCheckedAtMs(): Long? =
        prefs.getLong(KEY_LAST_CHECKED_AT_MS, 0L).takeIf { it > 0L }

    fun saveLastCheckedAtMs(timestampMs: Long) {
        prefs.edit().putLong(KEY_LAST_CHECKED_AT_MS, timestampMs).apply()
    }

    fun loadLastNotifiedFingerprint(): String? =
        prefs.getString(KEY_LAST_NOTIFIED_FINGERPRINT, null)?.takeIf { it.isNotBlank() }

    fun saveLastNotifiedFingerprint(fingerprint: String?) {
        prefs.edit().apply {
            if (fingerprint.isNullOrBlank()) remove(KEY_LAST_NOTIFIED_FINGERPRINT)
            else putString(KEY_LAST_NOTIFIED_FINGERPRINT, fingerprint)
        }.apply()
    }

    fun loadCachedManifest(): ApkUpdateManifest? {
        val raw = prefs.getString(KEY_CACHED_MANIFEST_JSON, null) ?: return null
        return runCatching { ApkUpdateManifest.fromJson(JSONObject(raw)) }.getOrNull()
    }

    fun saveCachedManifest(manifest: ApkUpdateManifest?) {
        prefs.edit().apply {
            if (manifest == null) remove(KEY_CACHED_MANIFEST_JSON)
            else putString(KEY_CACHED_MANIFEST_JSON, manifest.toJson().toString())
        }.apply()
    }

    fun loadLastInstalledRemoteUpdatedAtMs(): Long =
        prefs.getLong(KEY_LAST_INSTALLED_REMOTE_UPDATED_AT_MS, 0L).coerceAtLeast(0L)

    fun saveLastInstalledRemoteUpdatedAtMs(timestampMs: Long) {
        if (timestampMs <= 0L) return
        prefs.edit().putLong(KEY_LAST_INSTALLED_REMOTE_UPDATED_AT_MS, timestampMs).apply()
    }

    fun savePendingInstall(
        remoteUpdatedAtMs: Long,
        buildTimestampMs: Long,
        packageLastUpdateTimeMs: Long,
    ) {
        prefs.edit()
            .putLong(KEY_PENDING_INSTALL_REMOTE_UPDATED_AT_MS, remoteUpdatedAtMs.coerceAtLeast(0L))
            .putLong(KEY_PENDING_INSTALL_BUILD_TS_MS, buildTimestampMs.coerceAtLeast(0L))
            .putLong(KEY_PENDING_INSTALL_PKG_UPDATE_TIME_MS, packageLastUpdateTimeMs.coerceAtLeast(0L))
            .apply()
    }

    fun loadPendingInstall(): PendingInstallRecord? {
        val buildTs = prefs.getLong(KEY_PENDING_INSTALL_BUILD_TS_MS, 0L)
        if (buildTs <= 0L) return null
        return PendingInstallRecord(
            remoteUpdatedAtMs = prefs.getLong(KEY_PENDING_INSTALL_REMOTE_UPDATED_AT_MS, 0L),
            buildTimestampMs = buildTs,
            packageLastUpdateTimeMs = prefs.getLong(KEY_PENDING_INSTALL_PKG_UPDATE_TIME_MS, 0L),
        )
    }

    fun clearPendingInstall() {
        prefs.edit()
            .remove(KEY_PENDING_INSTALL_REMOTE_UPDATED_AT_MS)
            .remove(KEY_PENDING_INSTALL_BUILD_TS_MS)
            .remove(KEY_PENDING_INSTALL_PKG_UPDATE_TIME_MS)
            .apply()
    }

    fun clearSession() {
        prefs.edit()
            .remove(KEY_LAST_CHECKED_AT_MS)
            .remove(KEY_LAST_NOTIFIED_FINGERPRINT)
            .remove(KEY_CACHED_MANIFEST_JSON)
            .remove(KEY_PENDING_INSTALL_REMOTE_UPDATED_AT_MS)
            .remove(KEY_PENDING_INSTALL_BUILD_TS_MS)
            .remove(KEY_PENDING_INSTALL_PKG_UPDATE_TIME_MS)
            .apply()
    }

    data class PendingInstallRecord(
        val remoteUpdatedAtMs: Long,
        val buildTimestampMs: Long,
        val packageLastUpdateTimeMs: Long,
    )

    companion object {
        private const val PREFS_NAME = "bbc_radio2_app_updates"
        private const val KEY_LAST_CHECKED_AT_MS = "last_checked_at_ms"
        private const val KEY_LAST_NOTIFIED_FINGERPRINT = "last_notified_fingerprint"
        private const val KEY_CACHED_MANIFEST_JSON = "cached_manifest_json"
        private const val KEY_LAST_INSTALLED_REMOTE_UPDATED_AT_MS = "last_installed_remote_updated_at_ms"
        private const val KEY_PENDING_INSTALL_REMOTE_UPDATED_AT_MS = "pending_install_remote_updated_at_ms"
        private const val KEY_PENDING_INSTALL_BUILD_TS_MS = "pending_install_build_ts_ms"
        private const val KEY_PENDING_INSTALL_PKG_UPDATE_TIME_MS = "pending_install_pkg_update_time_ms"
    }
}
