package com.example.data

import com.example.ui.components.VideoSourceParser
import com.example.ui.components.VideoSourceType
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

data class YouTubeSearchVideo(
    val videoId: String,
    val url: String,
    val title: String,
    val channel: String,
    val duration: String?,
    val isLive: Boolean,
    val views: String?,
    val thumbnailUrl: String,
)

data class YouTubeOmnibarResult(
    val query: String,
    val suggestions: List<String> = emptyList(),
    val videos: List<YouTubeSearchVideo> = emptyList(),
)

data class DetectedMediaLink(
    val url: String,
    val domain: String,
    val sourceType: VideoSourceType,
    val fallbackTitle: String,
    val thumbnailUrl: String?,
)

data class OmnibarTabTarget(
    val id: String,
    val label: String,
    val keywords: String,
)

data class LocalOmnibarMatches(
    val mediaLink: DetectedMediaLink? = null,
    val stations: List<RadioStation> = emptyList(),
    val tabs: List<OmnibarTabTarget> = emptyList(),
)

object OmnibarSearchEngine {
    private val youtubeIdRegex = Regex("^[\\w-]{11}$")
    private val looksLikeUrlRegex = Regex("^(https?://|[a-z0-9-]+\\.[a-z]{2,}/)", RegexOption.IGNORE_CASE)
    private val liveLabelRegex = Regex("^live$", RegexOption.IGNORE_CASE)
    private val watchingRegex = Regex("watching", RegexOption.IGNORE_CASE)
    private val whitespaceRegex = Regex("\\s+")

    val OMNIBAR_TABS: List<OmnibarTabTarget> = listOf(
        OmnibarTabTarget("home", "Home & Watch Player", "home watch video player queue youtube stage"),
        OmnibarTabTarget("radio", "Radio Studio", "radio music stations fm live sleep timer"),
        OmnibarTabTarget("chat", "Live Chat", "chat messages"),
        OmnibarTabTarget("lounge", "Lounge & Party", "lounge party drinks beer water meals sleep status"),
        OmnibarTabTarget(
            "cuntybets",
            "CuntyBets · Live Football & Radio Coins",
            "cuntybets bet bets betting soccer football liga portugal brasileirao champions league odds radio coins saltybet",
        ),
        OmnibarTabTarget(
            "ai_doom",
            "AI World Domination",
            "ai doom world domination bad news deepfake layoffs scams global hourly",
        ),
    )

    fun normalizeQuery(raw: String): String =
        raw.trim().replace(whitespaceRegex, " ").take(120)

    fun detectMediaLink(raw: String): DetectedMediaLink? {
        val trimmed = raw.trim()
        if (trimmed.isBlank() || trimmed.any { it.isWhitespace() }) return null
        if (!looksLikeUrlRegex.containsMatchIn(trimmed)) return null

        val candidate = if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val uri = runCatching { URI(candidate) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.").orEmpty()
        if (!host.contains('.') || !uri.userInfo.isNullOrEmpty()) return null

        val parsed = VideoSourceParser.parse(candidate)
        val normalizedUrl = uri.toString()
        val thumb = if (parsed.type == VideoSourceType.YOUTUBE && !parsed.videoId.isNullOrBlank()) {
            "https://i.ytimg.com/vi/${parsed.videoId}/mqdefault.jpg"
        } else {
            null
        }
        val fallbackTitle = when (parsed.type) {
            VideoSourceType.YOUTUBE -> "YouTube video"
            VideoSourceType.VIMEO -> "Vimeo video"
            VideoSourceType.TWITCH -> "Twitch stream"
            VideoSourceType.DAILYMOTION -> "Dailymotion video"
            VideoSourceType.DIRECT_VIDEO -> uri.path?.substringAfterLast('/')?.ifBlank { host } ?: host
            VideoSourceType.WEB -> host
        }
        return DetectedMediaLink(
            url = normalizedUrl,
            domain = host,
            sourceType = parsed.type,
            fallbackTitle = fallbackTitle,
            thumbnailUrl = thumb,
        )
    }

    fun searchLocal(
        raw: String,
        stations: List<RadioStation>,
        limit: Int = 5,
    ): LocalOmnibarMatches {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return LocalOmnibarMatches()

        val mediaLink = detectMediaLink(trimmed)
        if (mediaLink != null) {
            return LocalOmnibarMatches(mediaLink = mediaLink)
        }

        val q = trimmed.lowercase()
        val matchedStations = stations.filter { station ->
            val moods = station.moods.joinToString(" ") { "${it.id} ${it.label}" }
            val hay = "${station.name} ${station.source} ${station.country} ${station.tagline} ${station.category.id} ${station.category.label} ${station.genre.label} $moods"
                .lowercase()
            hay.contains(q)
        }.take(limit)

        val matchedTabs = OMNIBAR_TABS.filter { tab ->
            tab.label.lowercase().contains(q) || tab.keywords.contains(q)
        }.take(3)

        return LocalOmnibarMatches(
            mediaLink = null,
            stations = matchedStations,
            tabs = matchedTabs,
        )
    }

    fun parseBackendResponse(rawJson: String): YouTubeOmnibarResult {
        val root = runCatching { JSONObject(rawJson) }.getOrNull()
            ?: return YouTubeOmnibarResult(query = "")
        val query = normalizeQuery(root.optString("query"))
        val suggestionsArr = root.optJSONArray("suggestions")
        val suggestions = buildList {
            if (suggestionsArr != null) {
                val seen = mutableSetOf<String>()
                for (i in 0 until suggestionsArr.length()) {
                    val item = suggestionsArr.optString(i)
                    val clean = normalizeQuery(item)
                    if (clean.isNotBlank() && clean != "null" && seen.add(clean.lowercase())) {
                        add(clean)
                    }
                }
            }
        }
        val videosArr = root.optJSONArray("videos")
        val videos = buildList {
            if (videosArr != null) {
                val seen = mutableSetOf<String>()
                for (i in 0 until videosArr.length()) {
                    val obj = videosArr.optJSONObject(i) ?: continue
                    val videoId = obj.optString("videoId").trim()
                    if (!youtubeIdRegex.matches(videoId) || !seen.add(videoId)) continue
                    val title = obj.optString("title").trim().take(200)
                    if (title.isBlank()) continue
                    val isLive = obj.optBoolean("isLive", false)
                    val duration = obj.optString("duration").takeIf { !isLive && it.isNotBlank() && it != "null" }
                    val views = obj.optString("views").takeIf { it.isNotBlank() && it != "null" }
                    val thumb = obj.optString("thumbnail")
                        .takeIf { it.startsWith("https://") }
                        ?: "https://i.ytimg.com/vi/$videoId/mqdefault.jpg"
                    val url = obj.optString("url")
                        .takeIf { it.startsWith("https://") }
                        ?: "https://www.youtube.com/watch?v=$videoId"
                    add(
                        YouTubeSearchVideo(
                            videoId = videoId,
                            url = url,
                            title = title,
                            channel = obj.optString("channel").trim().take(100),
                            duration = duration,
                            isLive = isLive,
                            views = views,
                            thumbnailUrl = thumb,
                        )
                    )
                }
            }
        }
        return YouTubeOmnibarResult(query = query, suggestions = suggestions, videos = videos)
    }

    fun parseSuggestResponse(rawJson: String, limit: Int = 5): List<String> {
        if (limit <= 0) return emptyList()
        val root = runCatching { JSONArray(rawJson) }.getOrNull() ?: return emptyList()
        val list = root.optJSONArray(1) ?: return emptyList()
        val seen = mutableSetOf<String>()
        val out = mutableListOf<String>()
        for (i in 0 until list.length()) {
            val raw = list.opt(i) as? String ?: continue
            val clean = normalizeQuery(raw)
            if (clean.isBlank()) continue
            if (seen.add(clean.lowercase())) {
                out.add(clean)
                if (out.size >= limit) break
            }
        }
        return out
    }

    fun parseInnerTubeSearchResponse(rawJson: String, limit: Int = 6): List<YouTubeSearchVideo> {
        if (limit <= 0) return emptyList()
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val sections = root
            .optJSONObject("contents")
            ?.optJSONObject("twoColumnSearchResultsRenderer")
            ?.optJSONObject("primaryContents")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
            ?: return emptyList()

        val renderers = mutableListOf<JSONObject>()
        for (s in 0 until sections.length()) {
            val items = sections.optJSONObject(s)
                ?.optJSONObject("itemSectionRenderer")
                ?.optJSONArray("contents")
                ?: continue
            for (i in 0 until items.length()) {
                val entry = items.optJSONObject(i) ?: continue
                entry.optJSONObject("videoRenderer")?.let {
                    renderers.add(it)
                    continue
                }
                entry.optJSONObject("richItemRenderer")
                    ?.optJSONObject("content")
                    ?.optJSONObject("videoRenderer")
                    ?.let {
                        renderers.add(it)
                        continue
                    }
                val shelfItems = entry.optJSONObject("shelfRenderer")
                    ?.optJSONObject("content")
                    ?.optJSONObject("verticalListRenderer")
                    ?.optJSONArray("items")
                if (shelfItems != null) {
                    for (j in 0 until shelfItems.length()) {
                        shelfItems.optJSONObject(j)?.optJSONObject("videoRenderer")?.let { renderers.add(it) }
                    }
                }
            }
        }

        val seen = mutableSetOf<String>()
        val results = mutableListOf<YouTubeSearchVideo>()
        for (renderer in renderers) {
            val videoId = renderer.optString("videoId").trim()
            if (!youtubeIdRegex.matches(videoId) || !seen.add(videoId)) continue
            val title = readText(renderer.optJSONObject("title")).take(200)
            if (title.isBlank()) continue
            val channel = (
                readFirstRun(renderer.optJSONObject("ownerText"))
                    .ifBlank { readFirstRun(renderer.optJSONObject("longBylineText")) }
                    .ifBlank { readFirstRun(renderer.optJSONObject("shortBylineText")) }
                ).take(100)
            val durationRaw = readText(renderer.optJSONObject("lengthText")).take(16).ifBlank { null }
            val viewsRaw = (
                readText(renderer.optJSONObject("shortViewCountText"))
                    .ifBlank { readText(renderer.optJSONObject("viewCountText")) }
                ).take(48).ifBlank { null }
            val isLive = detectLive(renderer, durationRaw, viewsRaw)

            results.add(
                YouTubeSearchVideo(
                    videoId = videoId,
                    url = "https://www.youtube.com/watch?v=$videoId",
                    title = title,
                    channel = channel,
                    duration = if (isLive) null else durationRaw,
                    isLive = isLive,
                    views = viewsRaw,
                    thumbnailUrl = "https://i.ytimg.com/vi/$videoId/mqdefault.jpg",
                )
            )
            if (results.size >= limit) break
        }
        return results
    }

    private fun readText(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText")
        if (simple.isNotBlank() && simple != "null") return simple.trim()
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            val text = runs.optJSONObject(i)?.optString("text").orEmpty()
            if (text != "null") sb.append(text)
        }
        return sb.toString().trim()
    }

    private fun readFirstRun(obj: JSONObject?): String {
        if (obj == null) return ""
        val runs = obj.optJSONArray("runs")
        if (runs != null) {
            for (i in 0 until runs.length()) {
                val text = runs.optJSONObject(i)?.optString("text").orEmpty().trim()
                if (text.isNotBlank() && text != "null") return text
            }
        }
        val simple = obj.optString("simpleText").trim()
        return if (simple != "null") simple else ""
    }

    private fun detectLive(renderer: JSONObject, duration: String?, views: String?): Boolean {
        val badges = renderer.optJSONArray("badges")
        if (badges != null) {
            for (i in 0 until badges.length()) {
                val meta = badges.optJSONObject(i)?.optJSONObject("metadataBadgeRenderer") ?: continue
                val style = meta.optString("style")
                val label = meta.optString("label").trim()
                if (style == "BADGE_STYLE_TYPE_LIVE_NOW" || liveLabelRegex.matches(label)) return true
            }
        }
        val overlays = renderer.optJSONArray("thumbnailOverlays")
        if (overlays != null) {
            for (i in 0 until overlays.length()) {
                val status = overlays.optJSONObject(i)?.optJSONObject("thumbnailOverlayTimeStatusRenderer") ?: continue
                if (status.optString("style") == "LIVE") return true
            }
        }
        return duration == null && views != null && watchingRegex.containsMatchIn(views)
    }
}
