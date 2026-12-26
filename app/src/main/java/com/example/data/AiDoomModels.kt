package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class AiDoomCategory(val id: String, val label: String) {
    ALL("all", "All"),
    SAFETY("safety", "Safety & Fails"),
    SCAMS("scams", "Scams & Deepfakes"),
    JOBS("jobs", "Jobs & Economy"),
    LAW("law", "Lawsuits & Bans"),
    SOCIAL("social", "Social Buzz"),
    ;

    companion object {
        fun fromId(raw: String?): AiDoomCategory =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: SAFETY
    }
}

enum class AiDoomSeverity(val wireValue: String, val label: String, val rank: Int) {
    CRITICAL("critical", "CRIT", 0),
    HIGH("high", "HIGH", 1),
    WATCH("watch", "WATCH", 2),
    ;

    companion object {
        fun fromWire(raw: String?): AiDoomSeverity =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: WATCH
    }
}

enum class AiDoomSourceKind(val wireValue: String) {
    NEWS("news"),
    REDDIT("reddit"),
    HN("hn"),
    BLUESKY("bluesky"),
    ;

    companion object {
        fun fromWire(raw: String?): AiDoomSourceKind =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: NEWS
    }
}

data class AiDoomItem(
    val id: String,
    val title: String,
    val originalTitle: String? = null,
    val sourceLang: String = "en",
    val translated: Boolean = false,
    val url: String,
    val source: String,
    val sourceKind: AiDoomSourceKind = AiDoomSourceKind.NEWS,
    val region: String = "Global",
    val flag: String = "🌍",
    val category: AiDoomCategory = AiDoomCategory.SAFETY,
    val severity: AiDoomSeverity = AiDoomSeverity.WATCH,
    val publishedAt: String,
)

data class AiDoomThreatLevel(
    val level: Int,
    val label: String,
    val score: Int,
    val summary: String,
)

data class AiDoomPayload(
    val items: List<AiDoomItem> = emptyList(),
    val fetchedAt: String = "",
    val nextUpdateAt: String = "",
    val translatedCount: Int = 0,
    val regionCount: Int = 0,
    val threat: AiDoomThreatLevel = AiDoomThreatLevel(
        level = 4,
        label = "QUIET",
        score = 15,
        summary = "No major AI chaos detected this hour.",
    ),
    val sourcesOk: Int = 0,
    val sourcesTotal: Int = 0,
)

data class AiDoomUiState(
    val payload: AiDoomPayload? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val lastLoadedAtMs: Long? = null,
)

object AiDoomEngine {
    const val REFRESH_INTERVAL_MS: Long = 60L * 60L * 1000L

    private val LANG_LABELS: Map<String, String> = mapOf(
        "en" to "EN",
        "pt" to "PT",
        "es" to "ES",
        "fr" to "FR",
        "de" to "DE",
        "ja" to "JA",
        "ko" to "KO",
        "zh" to "ZH",
        "it" to "IT",
        "ru" to "RU",
        "ar" to "AR",
    )

    private val CRITICAL_KEYWORDS = listOf(
        "killed",
        "death",
        "suicide",
        "weapon",
        "bioweapon",
        "cyberattack",
        "grid",
        "extinction",
        "catastroph",
        "mass layoff",
        "breach",
        "ransomware",
        "blackmail",
        "arrested",
        "sentenced",
        "emergency",
        "ban all",
    )

    private val HIGH_KEYWORDS = listOf(
        "layoff",
        "fired",
        "cut jobs",
        "job loss",
        "scam",
        "fraud",
        "deepfake",
        "lawsuit",
        "sued",
        "banned",
        "hack",
        "leaked",
        "privacy",
        "illegal",
        "hallucinat",
        "collapse",
        "fine",
        "fined",
        "copyright",
        "plagiar",
        "danger",
        "threat",
        "warning",
        "risk",
        "fail",
        "outage",
        "bias",
        "manipulat",
    )

    private val NEGATIVE_FILTER_KEYWORDS = CRITICAL_KEYWORDS + HIGH_KEYWORDS + listOf(
        "concern",
        "fear",
        "backlash",
        "protest",
        "critici",
        "investigation",
        "probe",
        "restrict",
        "crackdown",
        "misinformation",
        "disinformation",
        "slop",
        "burnout",
        "bubble",
        "crash",
        "wrong",
        "error",
        "mistake",
        "fake",
        "worst",
        "nightmare",
        "doom",
        "replace",
        "replaced",
        "replacing",
        "unsafe",
        "flaw",
        "vulnerab",
        "exploit",
        "stolen",
        "steal",
        "abuse",
        "harass",
    )

    private val AI_MENTION_REGEX = Regex(
        "\\b(ai|a\\.i\\.|llm|chatgpt|openai|anthropic|gemini|claude|midjourney|sora|deepmind|grok|copilot|deepfake|voice clone|artificial intelligence)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val JOBS_REGEX = Regex("(layoff|fired|job|worker|unemploy|replace|hiring|salary|economy|bubble|strike|redundan)")
    private val SCAMS_REGEX = Regex("(scam|fraud|deepfake|voice clone|impersonat|phish|fake|extort|blackmail|catfish)")
    private val LAW_REGEX = Regex("(lawsuit|sued|court|ban|banned|regulat|probe|investig|fine|fined|copyright|illegal|parliament|senate|eu )")

    fun langLabel(code: String): String = LANG_LABELS[code.lowercase()] ?: code.uppercase()

    fun isNegativeAiHeadline(text: String): Boolean {
        if (!AI_MENTION_REGEX.containsMatchIn(text)) return false
        val lower = text.lowercase()
        return NEGATIVE_FILTER_KEYWORDS.any { lower.contains(it) }
    }

    fun classifyCategory(text: String, sourceKind: AiDoomSourceKind): AiDoomCategory {
        val lower = text.lowercase()
        return when {
            JOBS_REGEX.containsMatchIn(lower) -> AiDoomCategory.JOBS
            SCAMS_REGEX.containsMatchIn(lower) -> AiDoomCategory.SCAMS
            LAW_REGEX.containsMatchIn(lower) -> AiDoomCategory.LAW
            sourceKind == AiDoomSourceKind.REDDIT ||
                sourceKind == AiDoomSourceKind.HN ||
                sourceKind == AiDoomSourceKind.BLUESKY -> AiDoomCategory.SOCIAL
            else -> AiDoomCategory.SAFETY
        }
    }

    fun scoreSeverity(text: String): AiDoomSeverity {
        val lower = text.lowercase()
        return when {
            CRITICAL_KEYWORDS.any { lower.contains(it) } -> AiDoomSeverity.CRITICAL
            HIGH_KEYWORDS.any { lower.contains(it) } -> AiDoomSeverity.HIGH
            else -> AiDoomSeverity.WATCH
        }
    }

    fun computeThreatLevel(items: List<AiDoomItem>): AiDoomThreatLevel {
        if (items.isEmpty()) {
            return AiDoomThreatLevel(
                level = 4,
                label = "QUIET",
                score = 15,
                summary = "No major AI chaos detected this hour.",
            )
        }
        val criticalCount = items.count { it.severity == AiDoomSeverity.CRITICAL }
        val highCount = items.count { it.severity == AiDoomSeverity.HIGH }
        val weighted = criticalCount * 11.0 + highCount * 4.0 + items.size * 1.4
        val score = max(12, min(99, weighted.roundToInt()))
        return when {
            score >= 78 -> AiDoomThreatLevel(
                level = 1,
                label = "SEVERE",
                score = score,
                summary = "Heavy global AI fallout — grab a strong coffee.",
            )
            score >= 55 -> AiDoomThreatLevel(
                level = 2,
                label = "ELEVATED",
                score = score,
                summary = "Multiple active incidents across news & social feeds.",
            )
            score >= 34 -> AiDoomThreatLevel(
                level = 3,
                label = "GUARDED",
                score = score,
                summary = "Steady stream of lawsuits, scams, and AI hiccups.",
            )
            else -> AiDoomThreatLevel(
                level = 4,
                label = "LOW",
                score = score,
                summary = "Mostly mild warnings & community grumbling right now.",
            )
        }
    }

    fun parseIsoMillis(iso: String): Long? {
        val trimmed = iso.trim()
        if (trimmed.isEmpty()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSX",
            "yyyy-MM-dd'T'HH:mm:ssX",
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                sdf.parse(trimmed)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    fun formatIsoUtc(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(millis))
    }

    fun formatTimeAgo(iso: String, nowMs: Long = System.currentTimeMillis()): String {
        val parsed = parseIsoMillis(iso) ?: return "now"
        val diffSec = max(0L, (nowMs - parsed) / 1000L)
        if (diffSec < 60L) return "just now"
        val diffMin = diffSec / 60L
        if (diffMin < 60L) return "${diffMin}m ago"
        val diffHr = diffMin / 60L
        if (diffHr < 24L) return "${diffHr}h ago"
        val diffDays = diffHr / 24L
        return "${diffDays}d ago"
    }

    fun formatNextScan(nextUpdateIso: String, nowMs: Long = System.currentTimeMillis()): String {
        val target = parseIsoMillis(nextUpdateIso) ?: return "soon"
        val diffMin = max(0L, ceil((target - nowMs) / 60_000.0).toLong())
        if (diffMin <= 0L) return "due now"
        return "${diffMin}m"
    }

    fun buildShareToChatMessage(item: AiDoomItem): String {
        val langTag = if (item.translated) " [EN ← ${langLabel(item.sourceLang)}]" else ""
        return "🤖☠️ ${item.flag} ${item.title}$langTag\n${item.source} · ${item.url}".take(2000)
    }

    fun parsePayload(json: JSONObject): AiDoomPayload {
        val itemsArr = json.optJSONArray("items") ?: JSONArray()
        val items = buildList {
            for (i in 0 until itemsArr.length()) {
                val obj = itemsArr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val title = obj.optString("title").trim()
                val url = obj.optString("url").trim()
                if (id.isEmpty() || title.isEmpty() || url.isEmpty()) continue
                add(
                    AiDoomItem(
                        id = id,
                        title = title,
                        originalTitle = obj.optString("originalTitle").takeIf { it.isNotBlank() && it != "null" },
                        sourceLang = obj.optString("sourceLang", "en").ifBlank { "en" },
                        translated = obj.optBoolean("translated", false),
                        url = url,
                        source = obj.optString("source", "World News").ifBlank { "World News" },
                        sourceKind = AiDoomSourceKind.fromWire(obj.optString("sourceKind")),
                        region = obj.optString("region", "Global").ifBlank { "Global" },
                        flag = obj.optString("flag", "🌍").ifBlank { "🌍" },
                        category = AiDoomCategory.fromId(obj.optString("category")),
                        severity = AiDoomSeverity.fromWire(obj.optString("severity")),
                        publishedAt = obj.optString("publishedAt"),
                    )
                )
            }
        }
        val threatObj = json.optJSONObject("threat")
        val threat = if (threatObj != null) {
            AiDoomThreatLevel(
                level = threatObj.optInt("level", 4).coerceIn(1, 4),
                label = threatObj.optString("label", "LOW").ifBlank { "LOW" },
                score = threatObj.optInt("score", 15).coerceIn(0, 100),
                summary = threatObj.optString("summary", "").ifBlank { computeThreatLevel(items).summary },
            )
        } else {
            computeThreatLevel(items)
        }
        return AiDoomPayload(
            items = items,
            fetchedAt = json.optString("fetchedAt"),
            nextUpdateAt = json.optString("nextUpdateAt"),
            translatedCount = json.optInt("translatedCount", items.count { it.translated }),
            regionCount = json.optInt("regionCount", items.map { it.region }.distinct().size),
            threat = threat,
            sourcesOk = json.optInt("sourcesOk", 0),
            sourcesTotal = json.optInt("sourcesTotal", 0),
        )
    }
}
