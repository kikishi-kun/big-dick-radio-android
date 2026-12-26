package com.example.update

import android.content.Context
import com.example.data.StudioCatalog
import org.json.JSONArray
import org.json.JSONObject

enum class ChangelogSource {
    BUNDLED,
    REMOTE_MANIFEST,
    INSTALLED_HISTORY,
}

data class ChangelogEntry(
    val version: String,
    val versionCode: Int? = null,
    val date: String? = null,
    val title: String? = null,
    val changes: List<String>,
    val source: ChangelogSource = ChangelogSource.BUNDLED,
) {
    val normalizedVersion: String
        get() = AppChangelogParser.normalizeVersion(version)

    fun displayVersionLabel(): String {
        val norm = normalizedVersion
        return if (norm.isNotBlank()) "v$norm" else version.ifBlank { "Update" }
    }

    fun toJson(): JSONObject = JSONObject()
        .put("version", normalizedVersion.ifBlank { version })
        .put("changes", JSONArray(changes))
        .put("source", source.name)
        .apply {
            if (versionCode != null && versionCode > 0) put("versionCode", versionCode)
            if (!date.isNullOrBlank()) put("date", date)
            if (!title.isNullOrBlank()) put("title", title)
        }

    companion object {
        fun fromJson(obj: JSONObject, defaultSource: ChangelogSource = ChangelogSource.BUNDLED): ChangelogEntry? {
            val rawVersion = obj.optNullable("version")
                ?: obj.optNullable("tagName")
                ?: obj.optNullable("tag_name")
                ?: obj.optNullable("releaseName")
                ?: obj.optNullable("release_name")
                ?: return null
            val version = AppChangelogParser.normalizeVersion(rawVersion).ifBlank { rawVersion }
            val versionCode = obj.optInt("versionCode", 0).takeIf { it > 0 }
                ?: obj.optInt("version_code", 0).takeIf { it > 0 }
                ?: obj.optInt("buildCode", 0).takeIf { it > 0 }
                ?: obj.optInt("build_code", 0).takeIf { it > 0 }
            val date = obj.optNullable("date")
                ?: obj.optNullable("publishedAt")?.take(10)
                ?: obj.optNullable("published_at")?.take(10)
                ?: obj.optNullable("updatedAt")?.take(10)
                ?: obj.optNullable("updated_at")?.take(10)
            val title = obj.optNullable("title")
                ?: obj.optNullable("name")
                ?: obj.optNullable("releaseName")
                ?: obj.optNullable("release_name")
            val changes = AppChangelogParser.extractEntryChanges(obj)
            if (changes.isEmpty()) return null
            val source = obj.optNullable("source")
                ?.let { raw -> runCatching { ChangelogSource.valueOf(raw) }.getOrNull() }
                ?: defaultSource
            return ChangelogEntry(
                version = version,
                versionCode = versionCode,
                date = date,
                title = title,
                changes = changes,
                source = source,
            )
        }

        private fun JSONObject.optNullable(key: String): String? =
            if (!has(key) || isNull(key)) null else optString(key).trim().takeIf { it.isNotBlank() && it != "null" }
    }
}

data class PostUpdateNotice(
    val previousVersion: String,
    val previousVersionCode: Int,
    val currentVersion: String,
    val currentVersionCode: Int,
    val entries: List<ChangelogEntry>,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("previousVersion", previousVersion)
        .put("previousVersionCode", previousVersionCode)
        .put("currentVersion", currentVersion)
        .put("currentVersionCode", currentVersionCode)
        .put("entries", JSONArray().apply { entries.forEach { put(it.toJson()) } })

    companion object {
        fun fromJson(obj: JSONObject): PostUpdateNotice? {
            val prevVersion = obj.optString("previousVersion").trim().takeIf { it.isNotBlank() } ?: return null
            val currVersion = obj.optString("currentVersion").trim().takeIf { it.isNotBlank() } ?: return null
            val prevCode = obj.optInt("previousVersionCode", 0)
            val currCode = obj.optInt("currentVersionCode", 0)
            val arr = obj.optJSONArray("entries") ?: JSONArray()
            val entries = buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let {
                        ChangelogEntry.fromJson(it, ChangelogSource.INSTALLED_HISTORY)?.let(::add)
                    }
                }
            }
            if (entries.isEmpty()) return null
            return PostUpdateNotice(
                previousVersion = prevVersion,
                previousVersionCode = prevCode,
                currentVersion = currVersion,
                currentVersionCode = currCode,
                entries = entries,
            )
        }
    }
}

data class ManifestReferenceUrls(
    val changelogUrl: String? = null,
    val releaseUrl: String? = null,
)

object AppChangelogParser {
    private val BULLET_PREFIX_REGEX = Regex("""^(?:[-*•]+|\d+[.)])\s+""")
    private val MARKDOWN_LINK_REGEX = Regex("""\[([^\]]+)]\([^)]+\)""")
    private val MARKDOWN_STYLE_REGEX = Regex("""(\*\*|__|~~|`)""")
    private val HTML_COMMENT_REGEX = Regex("""<!--[\s\S]*?-->""")
    private val GENERIC_PLACEHOLDER_REGEX = Regex(
        """^includes?\s+the\s+latest\b.*\b(?:fixes|improvements)\b\.?$""",
        RegexOption.IGNORE_CASE,
    )
    private val BOILERPLATE_PREFIXES = listOf(
        "asset:",
        "automated debug apk",
        "automated release apk",
        "automated apk",
        "automated build",
        "full changelog:",
        "built from commit",
        "sha256:",
        "checksum:",
        "download:",
    )

    private val EMBEDDED_VERSION_REGEX = Regex(
        """\bv(\d+\.\d+(?:\.\d+)?(?:-[0-9A-Za-z.-]+)?)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val NESTED_CONTAINER_KEYS = listOf(
        "release",
        "latestRelease",
        "latest_release",
        "update",
        "metadata",
        "data",
    )

    private val RAW_NOTE_KEYS = listOf(
        "releaseNotes",
        "release_notes",
        "releaseBody",
        "release_body",
        "changelog",
        "change_log",
        "changelogMarkdown",
        "changelog_markdown",
        "notes",
        "notesMarkdown",
        "notes_markdown",
        "body",
        "whatsNew",
        "whats_new",
        "description",
        "summary",
    )

    private val CHANGE_LIST_KEYS = listOf(
        "changes",
        "releaseNotes",
        "release_notes",
        "changelog",
        "change_log",
        "changelogMarkdown",
        "changelog_markdown",
        "notes",
        "notesMarkdown",
        "notes_markdown",
        "body",
        "releaseBody",
        "release_body",
        "whatsNew",
        "whats_new",
        "commits",
        "commitMessages",
        "commit_messages",
        "description",
        "summary",
    )

    private val ENTRY_LIST_KEYS = listOf(
        "changelogEntries",
        "changelog_entries",
        "releases",
        "changelog",
        "change_log",
    )

    private val CHANGELOG_URL_KEYS = listOf(
        "changelogUrl",
        "changelog_url",
        "releaseNotesUrl",
        "release_notes_url",
        "notesUrl",
        "notes_url",
    )

    private val RELEASE_URL_KEYS = listOf(
        "releaseUrl",
        "release_url",
        "htmlUrl",
        "html_url",
        "githubReleaseUrl",
        "github_release_url",
    )

    fun isGenericPlaceholder(text: String?): Boolean {
        val cleaned = text?.trim()?.takeIf { it.isNotBlank() } ?: return true
        val lower = cleaned.lowercase()
        return GENERIC_PLACEHOLDER_REGEX.matches(cleaned) ||
            lower == "bug fixes and improvements." ||
            lower == "bug fixes and improvements" ||
            lower == "latest fixes and improvements." ||
            lower == "latest fixes and improvements" ||
            lower == "no release notes provided." ||
            lower == "no release notes provided" ||
            lower == "no release notes." ||
            lower == "no release notes"
    }

    fun hasSpecificChanges(changes: List<String>): Boolean =
        changes.any { it.isNotBlank() && !isGenericPlaceholder(it) }

    fun normalizeVersion(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return ""
        val withoutV = trimmed.removePrefix("v").removePrefix("V")
        if (SemanticVersion.parse(withoutV) != null) return withoutV
        EMBEDDED_VERSION_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
        return withoutV
    }

    fun parseMarkdownNotes(raw: String?): List<String> {
        val initial = raw?.trim()?.takeIf { it.isNotBlank() } ?: return emptyList()
        val unescaped = if (!initial.contains('\n') && (initial.contains("\\n") || initial.contains("\\r\\n"))) {
            initial.replace("\\r\\n", "\n").replace("\\n", "\n")
        } else {
            initial
        }
        val text = HTML_COMMENT_REGEX.replace(unescaped, "")
        val lines = text.replace("\r\n", "\n").split('\n')
        val parsed = LinkedHashSet<String>()
        val fallbackLines = LinkedHashSet<String>()

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isBlank()) continue
            if (trimmed.startsWith("#")) continue
            if (trimmed.all { it == '-' || it == '_' || it == '=' || it == '*' }) continue

            val cleaned = cleanMarkdown(BULLET_PREFIX_REGEX.replace(trimmed, "")).trim()
            if (cleaned.isBlank()) continue
            val lower = cleaned.lowercase()
            if (lower.startsWith("chore: bump app version") || lower.contains("[skip ci]")) continue
            if (BOILERPLATE_PREFIXES.any { lower.startsWith(it) }) {
                fallbackLines.add(cleaned)
                continue
            }
            parsed.add(cleaned)
        }

        return if (parsed.isNotEmpty()) parsed.toList() else fallbackLines.toList()
    }

    fun extractEntryChanges(obj: JSONObject): List<String> {
        var genericFallback: List<String> = emptyList()
        for (key in CHANGE_LIST_KEYS) {
            if (!obj.has(key) || obj.isNull(key)) continue
            val items = extractChangeList(obj.opt(key))
            if (items.isNotEmpty()) {
                if (hasSpecificChanges(items)) return items
                if (genericFallback.isEmpty()) genericFallback = items
            }
        }
        return genericFallback
    }

    fun extractChangeList(rawValue: Any?): List<String> = when (rawValue) {
        null, JSONObject.NULL -> emptyList()
        is JSONArray -> {
            val result = LinkedHashSet<String>()
            for (i in 0 until rawValue.length()) {
                val item = rawValue.opt(i)
                when (item) {
                    is String -> parseMarkdownNotes(item).forEach { result.add(it) }
                    is JSONObject -> {
                        val commitMsg = extractCommitSubject(item)
                        if (commitMsg != null) {
                            result.add(commitMsg)
                        } else {
                            val nested = ChangelogEntry.fromJson(item, ChangelogSource.REMOTE_MANIFEST)
                            nested?.changes?.forEach { result.add(it) }
                                ?: extractEntryChanges(item).forEach { result.add(it) }
                        }
                    }
                }
            }
            result.toList()
        }
        is JSONObject -> {
            val nested = ChangelogEntry.fromJson(rawValue, ChangelogSource.REMOTE_MANIFEST)
            nested?.changes ?: extractEntryChanges(rawValue)
        }
        is String -> parseMarkdownNotes(rawValue)
        else -> emptyList()
    }

    private fun extractCommitSubject(obj: JSONObject): String? {
        val rawMessage = obj.optString("message").takeIf { obj.has("message") && !obj.isNull("message") }
            ?: obj.optJSONObject("commit")?.optString("message")
            ?: return null
        val firstLine = rawMessage.lineSequence().map { it.trim() }.firstOrNull { it.isNotBlank() } ?: return null
        val lower = firstLine.lowercase()
        if (lower.startsWith("chore: bump app version") || lower.contains("[skip ci]")) return null
        return cleanMarkdown(BULLET_PREFIX_REGEX.replace(firstLine, "")).trim().takeIf { it.isNotBlank() }
    }

    private fun candidateObjects(root: JSONObject): List<JSONObject> = buildList {
        add(root)
        for (key in NESTED_CONTAINER_KEYS) {
            root.optJSONObject(key)?.let(::add)
        }
    }

    fun parseManifestChangelogEntries(obj: JSONObject): List<ChangelogEntry> {
        for (candidate in candidateObjects(obj)) {
            for (key in ENTRY_LIST_KEYS) {
                val arr = candidate.optJSONArray(key) ?: continue
                val entries = buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        ChangelogEntry.fromJson(item, ChangelogSource.REMOTE_MANIFEST)?.let(::add)
                    }
                }
                if (entries.isNotEmpty()) return entries
            }
        }
        return emptyList()
    }

    fun parseManifestChanges(obj: JSONObject): Pair<String?, List<String>> {
        val candidates = candidateObjects(obj)
        var rawText: String? = null
        var genericRawText: String? = null
        for (candidate in candidates) {
            for (key in RAW_NOTE_KEYS) {
                if (!candidate.has(key) || candidate.isNull(key)) continue
                val value = candidate.opt(key)
                if (value is String) {
                    val trimmed = value.trim()
                    if (trimmed.isNotBlank() && trimmed != "null") {
                        val parsed = parseMarkdownNotes(trimmed)
                        if (hasSpecificChanges(parsed)) {
                            rawText = trimmed
                            break
                        } else if (genericRawText == null) {
                            genericRawText = trimmed
                        }
                    }
                }
            }
            if (rawText != null) break
        }
        val effectiveRaw = rawText ?: genericRawText

        var genericList: List<String> = emptyList()
        for (candidate in candidates) {
            for (key in CHANGE_LIST_KEYS) {
                if (!candidate.has(key) || candidate.isNull(key)) continue
                val items = extractChangeList(candidate.opt(key))
                if (items.isNotEmpty()) {
                    if (hasSpecificChanges(items)) {
                        return effectiveRaw to items
                    }
                    if (genericList.isEmpty()) genericList = items
                }
            }
        }
        return effectiveRaw to genericList
    }

    fun parseManifestReferenceUrls(obj: JSONObject): ManifestReferenceUrls {
        val candidates = candidateObjects(obj)
        val changelogUrl = firstNonBlankString(candidates, CHANGELOG_URL_KEYS)
        val releaseUrl = firstNonBlankString(candidates, RELEASE_URL_KEYS)
        return ManifestReferenceUrls(changelogUrl = changelogUrl, releaseUrl = releaseUrl)
    }

    private fun firstNonBlankString(objects: List<JSONObject>, keys: List<String>): String? {
        for (obj in objects) {
            for (key in keys) {
                if (!obj.has(key) || obj.isNull(key)) continue
                val value = obj.opt(key)
                if (value is String) {
                    val trimmed = value.trim()
                    if (trimmed.isNotBlank() && trimmed != "null") return trimmed
                }
            }
        }
        return null
    }

    fun findMatchingEntry(
        entries: List<ChangelogEntry>,
        version: String?,
        versionCode: Int?,
    ): ChangelogEntry? {
        if (entries.isEmpty()) return null
        val normVersion = normalizeVersion(version).takeIf { it.isNotBlank() && !it.equals("latest", ignoreCase = true) }
        val targetSem = SemanticVersion.parse(normVersion)
        if (targetSem != null) {
            entries.firstOrNull { entry ->
                val entrySem = SemanticVersion.parse(entry.normalizedVersion)
                entrySem != null && entrySem == targetSem &&
                    (versionCode == null || versionCode <= 0 || entry.versionCode == null || entry.versionCode == versionCode)
            }?.let { return it }
            entries.firstOrNull { entry ->
                val entrySem = SemanticVersion.parse(entry.normalizedVersion)
                entrySem != null && entrySem == targetSem
            }?.let { return it }
        }
        if (versionCode != null && versionCode > 0) {
            entries.firstOrNull { it.versionCode == versionCode }?.let { return it }
        }
        if (normVersion != null) {
            entries.firstOrNull { it.normalizedVersion.equals(normVersion, ignoreCase = true) }?.let { return it }
        }
        return null
    }

    fun parseBundledJson(raw: String): List<ChangelogEntry> {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return emptyList()
        val array = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> {
                val root = JSONObject(trimmed)
                root.optJSONArray("releases")
                    ?: root.optJSONArray("changelogEntries")
                    ?: root.optJSONArray("changelog_entries")
                    ?: root.optJSONArray("changelog")
                    ?: JSONArray()
            }
            else -> return emptyList()
        }
        return buildList {
            for (i in 0 until array.length()) {
                array.optJSONObject(i)?.let { obj ->
                    ChangelogEntry.fromJson(obj, ChangelogSource.BUNDLED)?.let(::add)
                }
            }
        }
    }

    fun mergeEntries(vararg lists: List<ChangelogEntry>): List<ChangelogEntry> {
        val byKey = LinkedHashMap<String, ChangelogEntry>()
        for (list in lists) {
            for (entry in list) {
                if (entry.changes.isEmpty()) continue
                val key = versionDedupKey(entry)
                val existing = byKey[key]
                if (existing == null) {
                    byKey[key] = entry
                } else {
                    val mergedChanges = LinkedHashSet<String>().apply {
                        if (existing.source == ChangelogSource.BUNDLED) {
                            addAll(existing.changes)
                            addAll(entry.changes)
                        } else if (entry.source == ChangelogSource.BUNDLED) {
                            addAll(entry.changes)
                            addAll(existing.changes)
                        } else {
                            addAll(existing.changes)
                            addAll(entry.changes)
                        }
                    }.toList()
                    byKey[key] = existing.copy(
                        versionCode = existing.versionCode ?: entry.versionCode,
                        date = existing.date ?: entry.date,
                        title = existing.title ?: entry.title,
                        changes = mergedChanges,
                        source = if (existing.source == ChangelogSource.BUNDLED || entry.source == ChangelogSource.BUNDLED) {
                            ChangelogSource.BUNDLED
                        } else {
                            existing.source
                        },
                    )
                }
            }
        }
        return byKey.values.sortedWith(CHANGELOG_COMPARATOR)
    }

    fun entriesBetween(
        allEntries: List<ChangelogEntry>,
        previousVersion: String,
        previousVersionCode: Int,
        currentVersion: String,
        currentVersionCode: Int,
    ): List<ChangelogEntry> {
        val prevSem = SemanticVersion.parse(previousVersion)
        val currSem = SemanticVersion.parse(currentVersion)
        val normCurr = normalizeVersion(currentVersion)

        val matched = allEntries.filter { entry ->
            val entrySem = SemanticVersion.parse(entry.normalizedVersion)
            val afterPrev = when {
                entrySem != null && prevSem != null -> {
                    val cmp = entrySem.compareTo(prevSem)
                    if (cmp != 0) cmp > 0
                    else (entry.versionCode ?: 0) > previousVersionCode
                }
                entry.versionCode != null && previousVersionCode > 0 -> entry.versionCode > previousVersionCode
                else -> entry.normalizedVersion != normalizeVersion(previousVersion)
            }
            val atOrBeforeCurr = when {
                entrySem != null && currSem != null -> {
                    val cmp = entrySem.compareTo(currSem)
                    if (cmp != 0) cmp <= 0
                    else entry.versionCode == null || currentVersionCode <= 0 || entry.versionCode <= currentVersionCode
                }
                entry.versionCode != null && currentVersionCode > 0 -> entry.versionCode <= currentVersionCode
                else -> true
            }
            afterPrev && atOrBeforeCurr
        }
        if (matched.isNotEmpty()) return matched.sortedWith(CHANGELOG_COMPARATOR)

        val exactCurrent = allEntries.firstOrNull {
            it.normalizedVersion == normCurr || (currentVersionCode > 0 && it.versionCode == currentVersionCode)
        }
        if (exactCurrent != null) return listOf(exactCurrent)

        return allEntries.firstOrNull()?.let { listOf(it) } ?: emptyList()
    }

    private fun cleanMarkdown(text: String): String {
        val linksStripped = MARKDOWN_LINK_REGEX.replace(text, "$1")
        return MARKDOWN_STYLE_REGEX.replace(linksStripped, "")
    }

    private fun versionDedupKey(entry: ChangelogEntry): String {
        val sem = SemanticVersion.parse(entry.normalizedVersion)
        if (sem != null) {
            return "sem:$sem"
        }
        if (entry.versionCode != null && entry.versionCode > 0) {
            return "code:${entry.versionCode}"
        }
        return "raw:${entry.normalizedVersion.lowercase()}"
    }

    private val CHANGELOG_COMPARATOR = Comparator<ChangelogEntry> { a, b ->
        val semA = SemanticVersion.parse(a.normalizedVersion)
        val semB = SemanticVersion.parse(b.normalizedVersion)
        when {
            semA != null && semB != null -> {
                val cmp = semB.compareTo(semA)
                if (cmp != 0) cmp
                else (b.versionCode ?: 0).compareTo(a.versionCode ?: 0)
            }
            semA != null -> -1
            semB != null -> 1
            else -> (b.versionCode ?: 0).compareTo(a.versionCode ?: 0)
        }
    }
}

object AppChangelogRepository {
    private const val ASSET_FILE = "changelog.json"

    @Volatile
    private var cachedBundled: List<ChangelogEntry>? = null

    fun loadBundled(context: Context): List<ChangelogEntry> {
        cachedBundled?.let { return it }
        val parsed = runCatching {
            context.applicationContext.assets.open(ASSET_FILE).bufferedReader().use { reader ->
                AppChangelogParser.parseBundledJson(reader.readText())
            }
        }.getOrDefault(emptyList())

        val fallback = StudioCatalog.RELEASE_NOTES.map { note ->
            ChangelogEntry(
                version = note.version,
                changes = note.changes,
                source = ChangelogSource.BUNDLED,
            )
        }
        val merged = AppChangelogParser.mergeEntries(parsed, fallback)
        cachedBundled = merged
        return merged
    }

    fun loadFullHistory(context: Context, prefs: AppUpdatePrefs): List<ChangelogEntry> {
        val bundled = loadBundled(context)
        val persisted = prefs.loadChangelogHistory()
        return AppChangelogParser.mergeEntries(bundled, persisted)
    }
}
