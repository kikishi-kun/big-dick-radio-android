package com.example.update

import com.example.BuildConfig
import com.example.data.SupabaseClient
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class SemanticVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: String? = null,
) : Comparable<SemanticVersion> {

    override fun compareTo(other: SemanticVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)

        val selfPre = preRelease?.takeIf { it.isNotBlank() }
        val otherPre = other.preRelease?.takeIf { it.isNotBlank() }
        if (selfPre == null && otherPre == null) return 0
        if (selfPre == null) return 1
        if (otherPre == null) return -1

        val selfParts = selfPre.split('.')
        val otherParts = otherPre.split('.')
        val minLen = minOf(selfParts.size, otherParts.size)
        for (i in 0 until minLen) {
            val a = selfParts[i]
            val b = otherParts[i]
            if (a == b) continue
            val aNum = a.toIntOrNull()
            val bNum = b.toIntOrNull()
            return when {
                aNum != null && bNum != null -> aNum.compareTo(bNum)
                aNum != null -> -1
                bNum != null -> 1
                else -> a.compareTo(b)
            }
        }
        return selfParts.size.compareTo(otherParts.size)
    }

    override fun toString(): String = buildString {
        append(major).append('.').append(minor).append('.').append(patch)
        if (!preRelease.isNullOrBlank()) {
            append('-').append(preRelease)
        }
    }

    companion object {
        private val SEMVER_REGEX = Regex(
            pattern = """^v?(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:-([0-9A-Za-z.-]+))?(?:\+.*)?$""",
            option = RegexOption.IGNORE_CASE,
        )
        private val EMBEDDED_VERSION_REGEX = Regex(
            pattern = """\bv(\d+\.\d+(?:\.\d+)?(?:-[0-9A-Za-z.-]+)?)\b""",
            option = RegexOption.IGNORE_CASE,
        )

        fun parse(raw: String?): SemanticVersion? {
            val trimmed = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
            val match = SEMVER_REGEX.matchEntire(trimmed) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
            val patch = match.groupValues[3].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
            val preRelease = match.groupValues[4].takeIf { it.isNotBlank() }
            return SemanticVersion(major, minor, patch, preRelease)
        }

        fun extractFromText(raw: String?): SemanticVersion? {
            val trimmed = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
            val match = EMBEDDED_VERSION_REGEX.find(trimmed) ?: return null
            return parse(match.groupValues[1])
        }
    }
}

data class ApkUpdateManifest(
    val available: Boolean,
    val configured: Boolean,
    val filename: String,
    val downloadUrl: String,
    val tagName: String?,
    val releaseName: String?,
    val sizeBytes: Long?,
    val updatedAt: String?,
    val updatedAtMs: Long?,
    val message: String? = null,
    val releaseNotes: String? = null,
    val changelog: List<String> = emptyList(),
    val changelogEntries: List<ChangelogEntry> = emptyList(),
    val changelogUrl: String? = null,
    val releaseUrl: String? = null,
) {
    val fingerprint: String
        get() = "${tagName.orEmpty()}|${releaseName.orEmpty()}|${updatedAt.orEmpty()}|${sizeBytes ?: 0L}"

    val parsedVersion: SemanticVersion?
        get() = SemanticVersion.parse(tagName) ?: SemanticVersion.extractFromText(releaseName)

    val parsedBuildCode: Int?
        get() = releaseName?.let { BUILD_CODE_REGEX.find(it)?.groupValues?.get(1)?.toIntOrNull() }
            ?: tagName?.let { BUILD_CODE_REGEX.find(it)?.groupValues?.get(1)?.toIntOrNull() }

    fun displayBadgeLabel(): String {
        val rawTag = tagName?.trim()?.takeIf { it.isNotBlank() }
        if (rawTag != null && SemanticVersion.parse(rawTag) != null) {
            val normalized = if (rawTag.startsWith("v", ignoreCase = true)) {
                "v${rawTag.substring(1)}"
            } else {
                "v$rawTag"
            }
            if (normalized.length <= 12) return normalized
        }
        val embedded = parsedVersion
        if (embedded != null) {
            val formatted = "v$embedded"
            if (formatted.length <= 12) return formatted
        }
        return "Update"
    }

    fun displayVersionOrRelease(): String {
        val embedded = parsedVersion
        if (embedded != null) return "v$embedded"
        releaseName?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        tagName?.trim()?.takeIf { it.isNotBlank() && !it.equals("latest", ignoreCase = true) }?.let { return it }
        return "New build"
    }

    fun formattedSize(): String? {
        val bytes = sizeBytes?.takeIf { it > 0L } ?: return null
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            val kb = (bytes.toDouble() / 1024.0).coerceAtLeast(1.0)
            String.format(Locale.US, "%.0f KB", kb)
        }
    }

    fun matchingChangelogEntry(): ChangelogEntry? =
        AppChangelogParser.findMatchingEntry(
            entries = changelogEntries,
            version = parsedVersion?.toString() ?: tagName ?: releaseName,
            versionCode = parsedBuildCode,
        )

    fun displayChanges(): List<String> {
        val fromParsed = AppChangelogParser.parseMarkdownNotes(releaseNotes)
        val fromMatchedEntry = matchingChangelogEntry()?.changes.orEmpty()
        val fromLatestEntry = changelogEntries
            .sortedByDescending { it.versionCode ?: 0 }
            .firstOrNull { AppChangelogParser.hasSpecificChanges(it.changes) }
            ?.changes
            ?: changelogEntries.firstOrNull { it.changes.isNotEmpty() }?.changes.orEmpty()

        val candidates = listOf(changelog, fromParsed, fromMatchedEntry, fromLatestEntry)
        candidates.firstOrNull { AppChangelogParser.hasSpecificChanges(it) }?.let { return it }
        return candidates.firstOrNull { it.isNotEmpty() }.orEmpty()
    }

    fun hasSpecificReleaseNotes(): Boolean =
        AppChangelogParser.hasSpecificChanges(displayChanges()) ||
            changelogEntries.any { AppChangelogParser.hasSpecificChanges(it.changes) }

    fun enrichWith(
        rawNotes: String? = null,
        directChanges: List<String> = emptyList(),
        entries: List<ChangelogEntry> = emptyList(),
    ): ApkUpdateManifest {
        val mergedEntries = if (entries.isNotEmpty()) {
            AppChangelogParser.mergeEntries(changelogEntries, entries)
        } else {
            changelogEntries
        }
        val nextRawNotes = when {
            AppChangelogParser.hasSpecificChanges(AppChangelogParser.parseMarkdownNotes(releaseNotes)) -> releaseNotes
            AppChangelogParser.hasSpecificChanges(AppChangelogParser.parseMarkdownNotes(rawNotes)) -> rawNotes
            !releaseNotes.isNullOrBlank() -> releaseNotes
            !rawNotes.isNullOrBlank() -> rawNotes
            else -> null
        }
        val nextChangelog = when {
            AppChangelogParser.hasSpecificChanges(changelog) -> changelog
            AppChangelogParser.hasSpecificChanges(directChanges) -> directChanges
            else -> {
                val parsed = AppChangelogParser.parseMarkdownNotes(nextRawNotes)
                val fromMatch = AppChangelogParser.findMatchingEntry(
                    entries = mergedEntries,
                    version = parsedVersion?.toString() ?: tagName ?: releaseName,
                    versionCode = parsedBuildCode,
                )?.changes.orEmpty()
                when {
                    AppChangelogParser.hasSpecificChanges(fromMatch) -> fromMatch
                    AppChangelogParser.hasSpecificChanges(parsed) -> parsed
                    changelog.isNotEmpty() -> changelog
                    directChanges.isNotEmpty() -> directChanges
                    fromMatch.isNotEmpty() -> fromMatch
                    else -> parsed
                }
            }
        }
        return copy(
            releaseNotes = nextRawNotes,
            changelog = nextChangelog,
            changelogEntries = mergedEntries,
        )
    }

    fun toChangelogEntry(source: ChangelogSource = ChangelogSource.REMOTE_MANIFEST): ChangelogEntry? {
        val items = displayChanges()
        if (items.isEmpty()) return null
        val matched = matchingChangelogEntry()
        val normalizedTag = AppChangelogParser.normalizeVersion(tagName)
            .takeIf { it.isNotBlank() && !it.equals("latest", ignoreCase = true) && SemanticVersion.parse(it) != null }
        val normalizedRelease = AppChangelogParser.normalizeVersion(releaseName)
            .takeIf { it.isNotBlank() && SemanticVersion.parse(it) != null }
        val versionStr = normalizedTag
            ?: normalizedRelease
            ?: parsedVersion?.toString()
            ?: matched?.normalizedVersion?.takeIf { it.isNotBlank() }
            ?: AppChangelogParser.normalizeVersion(tagName).takeIf { it.isNotBlank() && !it.equals("latest", ignoreCase = true) }
            ?: AppChangelogParser.normalizeVersion(releaseName).takeIf { it.isNotBlank() }
            ?: "Update"
        val cleanTitle = matched?.title?.takeIf { it.isNotBlank() }
            ?: releaseName?.trim()?.takeIf {
                it.isNotBlank() && !it.equals(displayVersionOrRelease(), ignoreCase = true)
            }
        return ChangelogEntry(
            version = versionStr,
            versionCode = parsedBuildCode ?: matched?.versionCode,
            date = updatedAt?.take(10) ?: matched?.date,
            title = cleanTitle,
            changes = items,
            source = source,
        )
    }

    fun toJson(): JSONObject = JSONObject()
        .put("available", available)
        .put("configured", configured)
        .put("filename", filename)
        .put("downloadUrl", downloadUrl)
        .apply {
            if (tagName != null) put("tagName", tagName)
            if (releaseName != null) put("releaseName", releaseName)
            if (sizeBytes != null) put("sizeBytes", sizeBytes)
            if (updatedAt != null) put("updatedAt", updatedAt)
            if (message != null) put("message", message)
            if (!releaseNotes.isNullOrBlank()) put("releaseNotes", releaseNotes)
            if (changelog.isNotEmpty()) put("changes", JSONArray(changelog))
            if (changelogEntries.isNotEmpty()) {
                put("changelogEntries", JSONArray().apply { changelogEntries.forEach { put(it.toJson()) } })
            }
            if (!changelogUrl.isNullOrBlank()) put("changelogUrl", changelogUrl)
            if (!releaseUrl.isNullOrBlank()) put("releaseUrl", releaseUrl)
        }

    companion object {
        private val BUILD_CODE_REGEX = Regex("""\bbuild\s+(\d+)\b""", RegexOption.IGNORE_CASE)

        fun fromJson(obj: JSONObject): ApkUpdateManifest {
            val available = obj.optBoolean("available", false)
            val configured = obj.optBoolean("configured", available)
            val filename = obj.optNullableString("filename") ?: "app-latest.apk"
            val downloadUrl = obj.optNullableString("downloadUrl") ?: AppUpdateClient.DEFAULT_APK_DOWNLOAD_PATH
            val tagName = obj.optNullableString("tagName") ?: obj.optNullableString("tag_name")
            val releaseName = obj.optNullableString("releaseName") ?: obj.optNullableString("release_name")
            val sizeBytes = if (obj.has("sizeBytes") && !obj.isNull("sizeBytes")) {
                obj.optLong("sizeBytes", -1L).takeIf { it > 0L }
            } else {
                null
            }
            val updatedAt = obj.optNullableString("updatedAt") ?: obj.optNullableString("updated_at")
            val updatedAtMs = SupabaseClient.parseIsoToMillis(updatedAt)
            val message = obj.optNullableString("message")
            val (rawNotes, parsedChanges) = AppChangelogParser.parseManifestChanges(obj)
            val parsedEntries = AppChangelogParser.parseManifestChangelogEntries(obj)
            val refs = AppChangelogParser.parseManifestReferenceUrls(obj)
            return ApkUpdateManifest(
                available = available,
                configured = configured,
                filename = filename,
                downloadUrl = downloadUrl,
                tagName = tagName,
                releaseName = releaseName,
                sizeBytes = sizeBytes,
                updatedAt = updatedAt,
                updatedAtMs = updatedAtMs,
                message = message,
                releaseNotes = rawNotes,
                changelog = parsedChanges,
                changelogEntries = parsedEntries,
                changelogUrl = refs.changelogUrl,
                releaseUrl = refs.releaseUrl,
            )
        }

        private fun JSONObject.optNullableString(key: String): String? =
            if (!has(key) || isNull(key)) null else optString(key).trim().takeIf { it.isNotBlank() && it != "null" }
    }
}

object AppUpdateVersionComparator {
    const val ROLLING_BUILD_GRACE_MS = 3L * 60L * 1000L

    fun isUpdateAvailable(
        manifest: ApkUpdateManifest,
        installedVersionName: String,
        installedBuildTimestampMs: Long,
        lastInstalledRemoteUpdatedAtMs: Long,
        installedVersionCode: Int = 0,
    ): Boolean {
        if (!manifest.available || !manifest.configured) return false

        val remoteSemVer = manifest.parsedVersion
        val installedSemVer = SemanticVersion.parse(installedVersionName)
        if (remoteSemVer != null && installedSemVer != null) {
            val cmp = remoteSemVer.compareTo(installedSemVer)
            if (cmp != 0) return cmp > 0
            val remoteBuildCode = manifest.parsedBuildCode
            if (remoteBuildCode != null && installedVersionCode > 0) {
                return remoteBuildCode > installedVersionCode
            }
            return false
        }

        val remoteUpdatedAtMs = manifest.updatedAtMs ?: return false
        val baseline = maxOf(
            installedBuildTimestampMs + ROLLING_BUILD_GRACE_MS,
            lastInstalledRemoteUpdatedAtMs,
        )
        return remoteUpdatedAtMs > baseline
    }
}

enum class AppUpdateStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    DOWNLOADING,
    READY_TO_INSTALL,
    NEEDS_INSTALL_PERMISSION,
    ERROR,
}

data class AppUpdateUiState(
    val installedVersion: String = BuildConfig.VERSION_NAME,
    val installedVersionCode: Int = BuildConfig.VERSION_CODE,
    val status: AppUpdateStatus = AppUpdateStatus.IDLE,
    val manifest: ApkUpdateManifest? = null,
    val downloadedApkPath: String? = null,
    val downloadBytesRead: Long = 0L,
    val downloadTotalBytes: Long = 0L,
    val lastCheckedAtMs: Long? = null,
    val errorMessage: String? = null,
    val changelogHistory: List<ChangelogEntry> = emptyList(),
    val postUpdateNotice: PostUpdateNotice? = null,
    val isRefreshingReleaseNotes: Boolean = false,
) {
    val hasUpdate: Boolean
        get() = manifest != null && status in setOf(
            AppUpdateStatus.UPDATE_AVAILABLE,
            AppUpdateStatus.DOWNLOADING,
            AppUpdateStatus.READY_TO_INSTALL,
            AppUpdateStatus.NEEDS_INSTALL_PERMISSION,
        )

    val downloadProgress: Float?
        get() = if (downloadTotalBytes > 0L) {
            (downloadBytesRead.toFloat() / downloadTotalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }

    val currentVersionEntry: ChangelogEntry?
        get() {
            val normInstalled = AppChangelogParser.normalizeVersion(installedVersion)
            return changelogHistory.firstOrNull {
                it.normalizedVersion == normInstalled ||
                    (installedVersionCode > 0 && it.versionCode == installedVersionCode)
            } ?: changelogHistory.firstOrNull()
        }

    fun effectiveIncomingManifest(): ApkUpdateManifest? {
        val base = manifest ?: return null
        if (base.hasSpecificReleaseNotes()) return base
        val historyMatch = AppChangelogParser.findMatchingEntry(
            entries = changelogHistory,
            version = base.parsedVersion?.toString() ?: base.tagName ?: base.releaseName,
            versionCode = base.parsedBuildCode,
        ) ?: return base
        return if (AppChangelogParser.hasSpecificChanges(historyMatch.changes)) {
            base.enrichWith(
                directChanges = historyMatch.changes,
                entries = listOf(historyMatch),
            )
        } else {
            base
        }
    }

    val hasIncomingReleaseNotes: Boolean
        get() = effectiveIncomingManifest()?.hasSpecificReleaseNotes() == true

    fun effectiveIncomingChanges(): List<String> =
        effectiveIncomingManifest()?.displayChanges().orEmpty()
}
