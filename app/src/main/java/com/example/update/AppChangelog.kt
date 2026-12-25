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
                ?: obj.optNullable("releaseName")
                ?: return null
            val version = AppChangelogParser.normalizeVersion(rawVersion).ifBlank { rawVersion }
            val versionCode = obj.optInt("versionCode", 0).takeIf { it > 0 }
                ?: obj.optInt("buildCode", 0).takeIf { it > 0 }
            val date = obj.optNullable("date") ?: obj.optNullable("updatedAt")?.take(10)
            val title = obj.optNullable("title") ?: obj.optNullable("name")
            val changes = when {
                obj.has("changes") && !obj.isNull("changes") -> AppChangelogParser.extractChangeList(obj.get("changes"))
                obj.has("notes") && !obj.isNull("notes") -> AppChangelogParser.extractChangeList(obj.get("notes"))
                obj.has("body") && !obj.isNull("body") -> AppChangelogParser.parseMarkdownNotes(obj.optString("body"))
                else -> emptyList()
            }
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

object AppChangelogParser {
    private val BULLET_PREFIX_REGEX = Regex("""^(?:[-*•]+|\d+[.)])\s+""")
    private val MARKDOWN_LINK_REGEX = Regex("""\[([^\]]+)]\([^)]+\)""")
    private val MARKDOWN_STYLE_REGEX = Regex("""(\*\*|__|~~|`)""")
    private val BOILERPLATE_PREFIXES = listOf(
        "asset:",
        "automated ",
        "full changelog:",
        "built from commit",
    )

    private val EMBEDDED_VERSION_REGEX = Regex(
        """\bv(\d+\.\d+(?:\.\d+)?(?:-[0-9A-Za-z.-]+)?)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun normalizeVersion(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return ""
        val withoutV = trimmed.removePrefix("v").removePrefix("V")
        if (SemanticVersion.parse(withoutV) != null) return withoutV
        EMBEDDED_VERSION_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
        return withoutV
    }

    fun parseMarkdownNotes(raw: String?): List<String> {
        val text = raw?.trim()?.takeIf { it.isNotBlank() } ?: return emptyList()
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
            if (BOILERPLATE_PREFIXES.any { lower.startsWith(it) }) {
                fallbackLines.add(cleaned)
                continue
            }
            parsed.add(cleaned)
        }

        return if (parsed.isNotEmpty()) parsed.toList() else fallbackLines.toList()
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
                        val nested = ChangelogEntry.fromJson(item, ChangelogSource.REMOTE_MANIFEST)
                        nested?.changes?.forEach { result.add(it) }
                    }
                }
            }
            result.toList()
        }
        is String -> parseMarkdownNotes(rawValue)
        else -> emptyList()
    }

    fun parseManifestChangelogEntries(obj: JSONObject): List<ChangelogEntry> {
        val candidateKeys = listOf("changelogEntries", "releases", "changelog")
        for (key in candidateKeys) {
            val arr = obj.optJSONArray(key) ?: continue
            val entries = buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    ChangelogEntry.fromJson(item, ChangelogSource.REMOTE_MANIFEST)?.let(::add)
                }
            }
            if (entries.isNotEmpty()) return entries
        }
        return emptyList()
    }

    fun parseManifestChanges(obj: JSONObject): Pair<String?, List<String>> {
        val rawNoteKeys = listOf("releaseNotes", "changelog", "notes", "body")
        var rawText: String? = null
        for (key in rawNoteKeys) {
            if (!obj.has(key) || obj.isNull(key)) continue
            val value = obj.opt(key)
            if (value is String && value.trim().isNotBlank() && value.trim() != "null") {
                rawText = value.trim()
                break
            }
        }

        val listKeys = listOf("changes", "changelog", "releaseNotes", "notes", "body")
        for (key in listKeys) {
            if (!obj.has(key) || obj.isNull(key)) continue
            val items = extractChangeList(obj.opt(key))
            if (items.isNotEmpty()) {
                return rawText to items
            }
        }
        return rawText to emptyList()
    }

    fun parseBundledJson(raw: String): List<ChangelogEntry> {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return emptyList()
        val array = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> {
                val root = JSONObject(trimmed)
                root.optJSONArray("releases") ?: root.optJSONArray("changelog") ?: JSONArray()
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
