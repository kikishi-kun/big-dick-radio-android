package com.example.update

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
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

    fun loadLastSeenVersionCode(): Int =
        prefs.getInt(KEY_LAST_SEEN_VERSION_CODE, 0).coerceAtLeast(0)

    fun loadLastSeenVersionName(): String? =
        prefs.getString(KEY_LAST_SEEN_VERSION_NAME, null)?.takeIf { it.isNotBlank() }

    fun saveLastSeenVersion(versionCode: Int, versionName: String) {
        prefs.edit()
            .putInt(KEY_LAST_SEEN_VERSION_CODE, versionCode.coerceAtLeast(0))
            .putString(KEY_LAST_SEEN_VERSION_NAME, versionName)
            .apply()
    }

    fun loadChangelogHistory(): List<ChangelogEntry> {
        val raw = prefs.getString(KEY_CHANGELOG_HISTORY_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let {
                        ChangelogEntry.fromJson(it, ChangelogSource.INSTALLED_HISTORY)?.let(::add)
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveChangelogHistory(entries: List<ChangelogEntry>) {
        val trimmed = entries.take(MAX_PERSISTED_ENTRIES)
        val arr = JSONArray().apply { trimmed.forEach { put(it.toJson()) } }
        prefs.edit().putString(KEY_CHANGELOG_HISTORY_JSON, arr.toString()).apply()
    }

    fun loadPendingPostUpdateNotice(): PostUpdateNotice? {
        val raw = prefs.getString(KEY_POST_UPDATE_NOTICE_JSON, null) ?: return null
        return runCatching { PostUpdateNotice.fromJson(JSONObject(raw)) }.getOrNull()
    }

    fun savePendingPostUpdateNotice(notice: PostUpdateNotice?) {
        prefs.edit().apply {
            if (notice == null) remove(KEY_POST_UPDATE_NOTICE_JSON)
            else putString(KEY_POST_UPDATE_NOTICE_JSON, notice.toJson().toString())
        }.apply()
    }

    fun savePendingInstall(
        remoteUpdatedAtMs: Long,
        buildTimestampMs: Long,
        packageLastUpdateTimeMs: Long,
        previousVersion: String? = null,
        previousVersionCode: Int = 0,
        targetVersion: String? = null,
        targetVersionCode: Int? = null,
        releaseName: String? = null,
        changelog: List<String> = emptyList(),
    ) {
        prefs.edit()
            .putLong(KEY_PENDING_INSTALL_REMOTE_UPDATED_AT_MS, remoteUpdatedAtMs.coerceAtLeast(0L))
            .putLong(KEY_PENDING_INSTALL_BUILD_TS_MS, buildTimestampMs.coerceAtLeast(0L))
            .putLong(KEY_PENDING_INSTALL_PKG_UPDATE_TIME_MS, packageLastUpdateTimeMs.coerceAtLeast(0L))
            .apply {
                if (!previousVersion.isNullOrBlank()) putString(KEY_PENDING_INSTALL_PREV_VERSION, previousVersion)
                else remove(KEY_PENDING_INSTALL_PREV_VERSION)
                putInt(KEY_PENDING_INSTALL_PREV_CODE, previousVersionCode.coerceAtLeast(0))
                if (!targetVersion.isNullOrBlank()) putString(KEY_PENDING_INSTALL_TARGET_VERSION, targetVersion)
                else remove(KEY_PENDING_INSTALL_TARGET_VERSION)
                if (targetVersionCode != null && targetVersionCode > 0) putInt(KEY_PENDING_INSTALL_TARGET_CODE, targetVersionCode)
                else remove(KEY_PENDING_INSTALL_TARGET_CODE)
                if (!releaseName.isNullOrBlank()) putString(KEY_PENDING_INSTALL_RELEASE_NAME, releaseName)
                else remove(KEY_PENDING_INSTALL_RELEASE_NAME)
                if (changelog.isNotEmpty()) putString(KEY_PENDING_INSTALL_CHANGELOG_JSON, JSONArray(changelog).toString())
                else remove(KEY_PENDING_INSTALL_CHANGELOG_JSON)
            }
            .apply()
    }

    fun loadPendingInstall(): PendingInstallRecord? {
        val buildTs = prefs.getLong(KEY_PENDING_INSTALL_BUILD_TS_MS, 0L)
        if (buildTs <= 0L) return null
        val rawChangelog = prefs.getString(KEY_PENDING_INSTALL_CHANGELOG_JSON, null)
        val changes = rawChangelog?.let { raw ->
            runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        arr.optString(i).trim().takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }.getOrDefault(emptyList())
        }.orEmpty()
        return PendingInstallRecord(
            remoteUpdatedAtMs = prefs.getLong(KEY_PENDING_INSTALL_REMOTE_UPDATED_AT_MS, 0L),
            buildTimestampMs = buildTs,
            packageLastUpdateTimeMs = prefs.getLong(KEY_PENDING_INSTALL_PKG_UPDATE_TIME_MS, 0L),
            previousVersion = prefs.getString(KEY_PENDING_INSTALL_PREV_VERSION, null)?.takeIf { it.isNotBlank() },
            previousVersionCode = prefs.getInt(KEY_PENDING_INSTALL_PREV_CODE, 0).coerceAtLeast(0),
            targetVersion = prefs.getString(KEY_PENDING_INSTALL_TARGET_VERSION, null)?.takeIf { it.isNotBlank() },
            targetVersionCode = prefs.getInt(KEY_PENDING_INSTALL_TARGET_CODE, 0).takeIf { it > 0 },
            releaseName = prefs.getString(KEY_PENDING_INSTALL_RELEASE_NAME, null)?.takeIf { it.isNotBlank() },
            changelog = changes,
        )
    }

    fun clearPendingInstall() {
        prefs.edit()
            .remove(KEY_PENDING_INSTALL_REMOTE_UPDATED_AT_MS)
            .remove(KEY_PENDING_INSTALL_BUILD_TS_MS)
            .remove(KEY_PENDING_INSTALL_PKG_UPDATE_TIME_MS)
            .remove(KEY_PENDING_INSTALL_PREV_VERSION)
            .remove(KEY_PENDING_INSTALL_PREV_CODE)
            .remove(KEY_PENDING_INSTALL_TARGET_VERSION)
            .remove(KEY_PENDING_INSTALL_TARGET_CODE)
            .remove(KEY_PENDING_INSTALL_RELEASE_NAME)
            .remove(KEY_PENDING_INSTALL_CHANGELOG_JSON)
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
            .remove(KEY_PENDING_INSTALL_PREV_VERSION)
            .remove(KEY_PENDING_INSTALL_PREV_CODE)
            .remove(KEY_PENDING_INSTALL_TARGET_VERSION)
            .remove(KEY_PENDING_INSTALL_TARGET_CODE)
            .remove(KEY_PENDING_INSTALL_RELEASE_NAME)
            .remove(KEY_PENDING_INSTALL_CHANGELOG_JSON)
            .apply()
    }

    data class PendingInstallRecord(
        val remoteUpdatedAtMs: Long,
        val buildTimestampMs: Long,
        val packageLastUpdateTimeMs: Long,
        val previousVersion: String? = null,
        val previousVersionCode: Int = 0,
        val targetVersion: String? = null,
        val targetVersionCode: Int? = null,
        val releaseName: String? = null,
        val changelog: List<String> = emptyList(),
    )

    companion object {
        private const val MAX_PERSISTED_ENTRIES = 50
        private const val PREFS_NAME = "bbc_radio2_app_updates"
        private const val KEY_LAST_CHECKED_AT_MS = "last_checked_at_ms"
        private const val KEY_LAST_NOTIFIED_FINGERPRINT = "last_notified_fingerprint"
        private const val KEY_CACHED_MANIFEST_JSON = "cached_manifest_json"
        private const val KEY_LAST_INSTALLED_REMOTE_UPDATED_AT_MS = "last_installed_remote_updated_at_ms"
        private const val KEY_LAST_SEEN_VERSION_CODE = "last_seen_version_code"
        private const val KEY_LAST_SEEN_VERSION_NAME = "last_seen_version_name"
        private const val KEY_CHANGELOG_HISTORY_JSON = "changelog_history_json"
        private const val KEY_POST_UPDATE_NOTICE_JSON = "post_update_notice_json"
        private const val KEY_PENDING_INSTALL_REMOTE_UPDATED_AT_MS = "pending_install_remote_updated_at_ms"
        private const val KEY_PENDING_INSTALL_BUILD_TS_MS = "pending_install_build_ts_ms"
        private const val KEY_PENDING_INSTALL_PKG_UPDATE_TIME_MS = "pending_install_pkg_update_time_ms"
        private const val KEY_PENDING_INSTALL_PREV_VERSION = "pending_install_prev_version"
        private const val KEY_PENDING_INSTALL_PREV_CODE = "pending_install_prev_code"
        private const val KEY_PENDING_INSTALL_TARGET_VERSION = "pending_install_target_version"
        private const val KEY_PENDING_INSTALL_TARGET_CODE = "pending_install_target_code"
        private const val KEY_PENDING_INSTALL_RELEASE_NAME = "pending_install_release_name"
        private const val KEY_PENDING_INSTALL_CHANGELOG_JSON = "pending_install_changelog_json"
    }
}
