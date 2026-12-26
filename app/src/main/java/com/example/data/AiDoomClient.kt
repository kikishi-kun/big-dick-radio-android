package com.example.data

import android.content.Context
import com.example.auth.SupabaseAuthManager
import com.example.update.AppUpdateClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Network client for AI World Domination:
 * 1. Primary: fetches `/api/ai-doom` from the Together On Air web server.
 * 2. Fallback: scrapes the 8 regional Google News RSS feeds, Hacker News, Reddit,
 *    and Bluesky directly on-device and auto-translates non-English headlines.
 */
object AiDoomClient {
    private const val UA = "Mozilla/5.0 (compatible; BigDickRadioAndroid/1.0; +https://github.com/kikishi-kun/big-dick-radio-android)"
    private const val TRANSLATE_URL = "https://translate.googleapis.com/translate_a/single"
    private const val MAX_TRANSLATION_CACHE = 400

    private data class NewsEdition(
        val lang: String,
        val region: String,
        val flag: String,
        val url: String,
    )

    private data class RawCandidate(
        val id: String,
        val title: String,
        val sourceLang: String,
        val url: String,
        val source: String,
        val sourceKind: AiDoomSourceKind,
        val region: String,
        val flag: String,
        val publishedAt: String,
    )

    private val NEWS_EDITIONS = listOf(
        NewsEdition(
            lang = "en",
            region = "Global",
            flag = "🌍",
            url = "https://news.google.com/rss/search?q=(AI+OR+%22artificial+intelligence%22)+(layoffs+OR+scam+OR+deepfake+OR+lawsuit+OR+hack+OR+danger+OR+ban+OR+fraud+OR+hallucination)&hl=en-US&gl=US&ceid=US:en",
        ),
        NewsEdition(
            lang = "pt",
            region = "PT / BR",
            flag = "🇵🇹",
            url = "https://news.google.com/rss/search?q=(%22intelig%C3%AAncia+artificial%22+OR+IA)+(demiss%C3%A3o+OR+burla+OR+fraude+OR+perigo+OR+processo+OR+deepfake+OR+desemprego)&hl=pt-PT&gl=PT&ceid=PT:pt-150",
        ),
        NewsEdition(
            lang = "es",
            region = "ES / LatAm",
            flag = "🇪🇸",
            url = "https://news.google.com/rss/search?q=(%22inteligencia+artificial%22+OR+IA)+(despidos+OR+estafa+OR+fraude+OR+peligro+OR+demanda+OR+deepfake)&hl=es&gl=ES&ceid=ES:es",
        ),
        NewsEdition(
            lang = "fr",
            region = "France",
            flag = "🇫🇷",
            url = "https://news.google.com/rss/search?q=(%22intelligence+artificielle%22+OR+IA)+(licenciements+OR+arnaque+OR+danger+OR+deepfake+OR+fraude+OR+proc%C3%A8s)&hl=fr&gl=FR&ceid=FR:fr",
        ),
        NewsEdition(
            lang = "de",
            region = "Germany",
            flag = "🇩🇪",
            url = "https://news.google.com/rss/search?q=(%22K%C3%BCnstliche+Intelligenz%22+OR+KI)+(Entlassungen+OR+Betrug+OR+Gefahr+OR+Deepfake+OR+Klage+OR+Warnung)&hl=de&gl=DE&ceid=DE:de",
        ),
        NewsEdition(
            lang = "ja",
            region = "Japan",
            flag = "🇯🇵",
            url = "https://news.google.com/rss/search?q=(AI+OR+%E4%BA%BA%E5%B7%A5%E7%9F%A5%E8%83%BD)+(%E8%A7%A3%E9%9B%87+OR+%E8%A9%90%E6%AC%BA+OR+%E5%8D%B1%E9%99%BA+OR+%E3%83%87%E3%82%A3%E3%83%BC%E3%83%97%E3%83%95%E3%82%A7%E3%82%A4%E3%82%AF+OR+%E8%A8%B4%E8%A8%9F)&hl=ja&gl=JP&ceid=JP:ja",
        ),
        NewsEdition(
            lang = "ko",
            region = "Korea",
            flag = "🇰🇷",
            url = "https://news.google.com/rss/search?q=(AI+OR+%EC%9D%B8%EA%B3%B5%EC%A7%80%EB%8A%A5)+(%ED%95%B4%EA%B3%A0+OR+%EC%82%AC%EA%B8%B0+OR+%EC%9C%84%ED%97%98+OR+%EB%94%A5%ED%8E%98%EC%9D%B4%ED%81%AC+OR+%EC%86%8C%EC%86%A1)&hl=ko&gl=KR&ceid=KR:ko",
        ),
        NewsEdition(
            lang = "zh",
            region = "Taiwan / ZH",
            flag = "🇹🇼",
            url = "https://news.google.com/rss/search?q=(AI+OR+%E4%BA%BA%E5%B7%A5%E6%99%BA%E6%85%A7)+(%E8%A3%81%E5%93%A1+OR+%E8%A9%90%E9%A8%99+OR+%E5%8D%B1%E9%9A%AA+OR+%E6%8F%9B%E8%87%89+OR+%E8%A8%B4%E8%A8%9F)&hl=zh-TW&gl=TW&ceid=TW:zh-Hant",
        ),
    )

    private val translationCache = ConcurrentHashMap<String, String>()
    @Volatile private var cachedFallbackPayload: AiDoomPayload? = null
    @Volatile private var cachedFallbackAtMs: Long = 0L

    private val itemBlockRegex = Regex("<item\\b[\\s\\S]*?</item>", RegexOption.IGNORE_CASE)
    private val cdataRegex = Regex("<!\\[CDATA\\[([\\s\\S]*?)]]>")
    private val numericEntityRegex = Regex("&#(\\d+);")
    private val htmlTagRegex = Regex("<[^>]+>")
    private val nonAlnumRegex = Regex("[^a-z0-9]+")
    private val whitespaceRegex = Regex("\\s+")

    suspend fun fetchHourlyFeed(
        context: Context,
        force: Boolean = false,
    ): Result<AiDoomPayload> = withContext(Dispatchers.IO) {
        val primaryError = try {
            val baseUrl = SupabaseConfig.getSyncedWebUrl(context) ?: AppUpdateClient.DEFAULT_UPDATE_BASE_URL
            if (SupabaseConfig.isSafeBaseUrl(baseUrl)) {
                val payload = fetchFromWebApi(context, baseUrl, force)
                if (payload != null) {
                    return@withContext Result.success(payload)
                }
            }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpAuthException) {
            return@withContext Result.failure(e)
        } catch (e: Exception) {
            e
        }

        try {
            val now = System.currentTimeMillis()
            val cached = cachedFallbackPayload
            if (!force && cached != null && now - cachedFallbackAtMs < AiDoomEngine.REFRESH_INTERVAL_MS) {
                return@withContext Result.success(cached)
            }
            val scraped = scrapeDirect()
            if (scraped.items.isNotEmpty() || cached == null) {
                cachedFallbackPayload = scraped
                cachedFallbackAtMs = System.currentTimeMillis()
            }
            val resultPayload = cachedFallbackPayload ?: scraped
            if (resultPayload.items.isEmpty() && resultPayload.sourcesOk == 0 && primaryError != null) {
                Result.failure(primaryError)
            } else {
                Result.success(resultPayload)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(primaryError ?: e)
        }
    }

    private suspend fun fetchFromWebApi(context: Context, baseUrl: String, force: Boolean): AiDoomPayload? {
        val token = SupabaseAuthManager.getFreshAccessToken(context, forceRefresh = false)
            ?: return null
        val url = "${baseUrl.trimEnd('/')}/api/ai-doom?force=${if (force) "true" else "false"}"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .header("Cache-Control", "no-cache")
            .get()
            .build()
        SupabaseClient.http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return null
            val body = res.body?.string().orEmpty()
            if (body.isBlank()) return null
            return AiDoomEngine.parsePayload(JSONObject(body))
        }
    }

    private suspend fun scrapeDirect(): AiDoomPayload = coroutineScope {
        val newsDeferred = NEWS_EDITIONS.map { ed -> async { fetchNewsEdition(ed) } }
        val hnDeferred = async { fetchHackerNews() }
        val redditDeferred = async { fetchReddit() }
        val bskyDeferred = async { fetchBluesky() }

        val allResults = newsDeferred.awaitAll() + listOf(
            hnDeferred.await(),
            redditDeferred.await(),
            bskyDeferred.await(),
        )

        var sourcesOk = 0
        val raw = mutableListOf<RawCandidate>()
        for (res in allResults) {
            if (res != null) {
                sourcesOk += 1
                raw.addAll(res)
            }
        }

        val deduped = dedupeCandidates(raw).take(42)
        val translated = deduped.map { c ->
            async {
                val needsTranslate = c.sourceLang != "en"
                val enTitle = if (needsTranslate) translateToEnglish(c.title, c.sourceLang) else c.title
                val didTranslate = needsTranslate && !enTitle.equals(c.title, ignoreCase = true)
                AiDoomItem(
                    id = c.id,
                    title = enTitle,
                    originalTitle = if (didTranslate) c.title else null,
                    sourceLang = c.sourceLang,
                    translated = didTranslate,
                    url = c.url,
                    source = c.source,
                    sourceKind = c.sourceKind,
                    region = c.region,
                    flag = c.flag,
                    category = AiDoomEngine.classifyCategory(enTitle, c.sourceKind),
                    severity = AiDoomEngine.scoreSeverity(enTitle),
                    publishedAt = c.publishedAt,
                )
            }
        }.awaitAll()

        val sorted = translated.sortedWith(
            compareBy<AiDoomItem> { it.severity.rank }
                .thenByDescending { AiDoomEngine.parseIsoMillis(it.publishedAt) ?: 0L }
        ).take(36)

        val now = System.currentTimeMillis()
        AiDoomPayload(
            items = sorted,
            fetchedAt = AiDoomEngine.formatIsoUtc(now),
            nextUpdateAt = AiDoomEngine.formatIsoUtc(now + AiDoomEngine.REFRESH_INTERVAL_MS),
            translatedCount = sorted.count { it.translated },
            regionCount = sorted.map { it.region }.distinct().size,
            threat = AiDoomEngine.computeThreatLevel(sorted),
            sourcesOk = sourcesOk,
            sourcesTotal = allResults.size,
        )
    }

    private fun fetchNewsEdition(edition: NewsEdition): List<RawCandidate>? = runCatching {
        val req = Request.Builder()
            .url(edition.url)
            .header("User-Agent", UA)
            .header("Accept", "application/rss+xml, application/xml, text/xml")
            .get()
            .build()
        SupabaseClient.http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return null
            val xml = res.body?.string().orEmpty()
            val blocks = itemBlockRegex.findAll(xml).take(8).toList()
            buildList {
                for (match in blocks) {
                    val block = match.value
                    val rawTitle = extractTag(block, "title")
                    val link = safeUrl(extractTag(block, "link")) ?: continue
                    if (rawTitle.isBlank()) continue
                    val sourceTag = extractTag(block, "source")
                    val dashIdx = rawTitle.lastIndexOf(" - ")
                    val title = if (dashIdx > 12) rawTitle.substring(0, dashIdx).trim() else rawTitle
                    val source = sourceTag.ifBlank {
                        if (dashIdx > 12) rawTitle.substring(dashIdx + 3).trim() else "World News"
                    }
                    val pubDate = extractTag(block, "pubDate")
                    add(
                        RawCandidate(
                            id = stableId(link),
                            title = title,
                            sourceLang = edition.lang,
                            url = link,
                            source = source.take(48),
                            sourceKind = AiDoomSourceKind.NEWS,
                            region = edition.region,
                            flag = edition.flag,
                            publishedAt = parseRssDateToIso(pubDate),
                        )
                    )
                }
            }
        }
    }.getOrNull()

    private fun fetchHackerNews(): List<RawCandidate>? = runCatching {
        val url = "https://hn.algolia.com/api/v1/search_by_date?query=AI%20scam%20OR%20layoffs%20OR%20deepfake%20OR%20lawsuit%20OR%20ban%20OR%20danger&tags=story&hitsPerPage=18"
        val req = Request.Builder().url(url).header("User-Agent", UA).get().build()
        SupabaseClient.http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return null
            val hits = JSONObject(res.body?.string().orEmpty()).optJSONArray("hits") ?: return emptyList()
            buildList {
                for (i in 0 until hits.length()) {
                    val hit = hits.optJSONObject(i) ?: continue
                    val title = hit.optString("title").trim()
                    if (title.isBlank() || !AiDoomEngine.isNegativeAiHeadline(title)) continue
                    val objectId = hit.optString("objectID")
                    val rawUrl = hit.optString("url").takeIf { it.isNotBlank() && it != "null" }
                        ?: "https://news.ycombinator.com/item?id=$objectId"
                    val link = safeUrl(rawUrl) ?: continue
                    add(
                        RawCandidate(
                            id = stableId("hn-${objectId.ifBlank { link }}"),
                            title = title,
                            sourceLang = "en",
                            url = link,
                            source = "Hacker News",
                            sourceKind = AiDoomSourceKind.HN,
                            region = "Global",
                            flag = "🟠",
                            publishedAt = hit.optString("created_at").ifBlank { AiDoomEngine.formatIsoUtc(System.currentTimeMillis()) },
                        )
                    )
                    if (size >= 8) break
                }
            }
        }
    }.getOrNull()

    private fun fetchReddit(): List<RawCandidate>? = runCatching {
        val url = "https://www.reddit.com/r/technology+artificial+singularity/new.json?limit=35"
        val req = Request.Builder().url(url).header("User-Agent", UA).get().build()
        SupabaseClient.http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return null
            val children = JSONObject(res.body?.string().orEmpty())
                .optJSONObject("data")
                ?.optJSONArray("children")
                ?: return emptyList()
            buildList {
                for (i in 0 until children.length()) {
                    val post = children.optJSONObject(i)?.optJSONObject("data") ?: continue
                    val title = post.optString("title").trim()
                    if (title.isBlank() || !AiDoomEngine.isNegativeAiHeadline(title)) continue
                    val permalink = post.optString("permalink")
                    val link = safeUrl("https://www.reddit.com$permalink") ?: continue
                    val createdUtc = post.optDouble("created_utc", 0.0)
                    val publishedAt = if (createdUtc > 0.0) {
                        AiDoomEngine.formatIsoUtc((createdUtc * 1000.0).toLong())
                    } else {
                        AiDoomEngine.formatIsoUtc(System.currentTimeMillis())
                    }
                    add(
                        RawCandidate(
                            id = stableId("reddit-${post.optString("id").ifBlank { link }}"),
                            title = title,
                            sourceLang = "en",
                            url = link,
                            source = "r/${post.optString("subreddit", "technology").ifBlank { "technology" }}",
                            sourceKind = AiDoomSourceKind.REDDIT,
                            region = "Social",
                            flag = "👽",
                            publishedAt = publishedAt,
                        )
                    )
                    if (size >= 8) break
                }
            }
        }
    }.getOrNull()

    private fun fetchBluesky(): List<RawCandidate>? = runCatching {
        val url = "https://public.api.bsky.app/xrpc/app.bsky.feed.searchPosts?q=AI+deepfake+OR+layoffs+OR+scam+OR+lawsuit&limit=15&sort=latest"
        val req = Request.Builder().url(url).header("User-Agent", UA).get().build()
        SupabaseClient.http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return null
            val posts = JSONObject(res.body?.string().orEmpty()).optJSONArray("posts") ?: return emptyList()
            buildList {
                for (i in 0 until posts.length()) {
                    val post = posts.optJSONObject(i) ?: continue
                    val record = post.optJSONObject("record") ?: continue
                    val rawText = record.optString("text").replace(whitespaceRegex, " ").trim()
                    if (rawText.length < 28) continue
                    val handle = post.optJSONObject("author")?.optString("handle")?.ifBlank { "bsky.social" } ?: "bsky.social"
                    val uri = post.optString("uri")
                    val postId = uri.substringAfterLast('/', "")
                    val link = if (postId.isNotBlank()) {
                        "https://bsky.app/profile/$handle/post/$postId"
                    } else {
                        "https://bsky.app/profile/$handle"
                    }
                    val title = if (rawText.length > 180) rawText.take(180) + "…" else rawText
                    add(
                        RawCandidate(
                            id = stableId("bsky-${uri.ifBlank { rawText }}"),
                            title = title,
                            sourceLang = "en",
                            url = link,
                            source = "@$handle",
                            sourceKind = AiDoomSourceKind.BLUESKY,
                            region = "Social",
                            flag = "🦋",
                            publishedAt = record.optString("createdAt").ifBlank { AiDoomEngine.formatIsoUtc(System.currentTimeMillis()) },
                        )
                    )
                    if (size >= 6) break
                }
            }
        }
    }.getOrNull()

    private fun translateToEnglish(text: String, sourceLang: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || sourceLang == "en") return trimmed
        val key = "$sourceLang:$trimmed"
        translationCache[key]?.let { return it }

        return runCatching {
            val encodedSl = URLEncoder.encode(sourceLang, "UTF-8")
            val encodedQ = URLEncoder.encode(trimmed.take(320), "UTF-8")
            val endpoint = "$TRANSLATE_URL?client=gtx&sl=$encodedSl&tl=en&dt=t&q=$encodedQ"
            val req = Request.Builder().url(endpoint).header("User-Agent", UA).get().build()
            SupabaseClient.http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return trimmed
                val outer = JSONArray(res.body?.string().orEmpty())
                val segments = outer.optJSONArray(0) ?: return trimmed
                val sb = StringBuilder()
                for (i in 0 until segments.length()) {
                    val seg = segments.optJSONArray(i) ?: continue
                    val part = seg.optString(0)
                    if (part.isNotEmpty() && part != "null") sb.append(part)
                }
                val translated = sb.toString().trim()
                if (translated.isEmpty()) return trimmed
                if (translationCache.size >= MAX_TRANSLATION_CACHE) {
                    translationCache.keys.firstOrNull()?.let { translationCache.remove(it) }
                }
                translationCache[key] = translated
                translated
            }
        }.getOrDefault(trimmed)
    }

    private fun dedupeCandidates(candidates: List<RawCandidate>): List<RawCandidate> {
        val seenUrls = HashSet<String>()
        val seenTitles = HashSet<String>()
        val out = mutableListOf<RawCandidate>()
        for (item in candidates) {
            val titleKey = item.title.lowercase().replace(nonAlnumRegex, " ").trim().take(54)
            if (item.url in seenUrls) continue
            if (titleKey.length > 12 && titleKey in seenTitles) continue
            seenUrls.add(item.url)
            if (titleKey.length > 12) seenTitles.add(titleKey)
            out.add(item)
        }
        return out
    }

    private fun extractTag(block: String, tag: String): String {
        val regex = Regex("<$tag(?:\\s[^>]*)?>([\\s\\S]*?)</$tag>", RegexOption.IGNORE_CASE)
        val raw = regex.find(block)?.groupValues?.getOrNull(1) ?: return ""
        return decodeXmlEntities(raw)
    }

    private fun decodeXmlEntities(text: String): String {
        var out = text.replace(cdataRegex) { it.groupValues[1] }
        out = out
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
        out = numericEntityRegex.replace(out) { m ->
            val cp = m.groupValues[1].toIntOrNull()
            if (cp != null && Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else ""
        }
        return out.replace(htmlTagRegex, "").trim()
    }

    private fun safeUrl(raw: String): String? = runCatching {
        val uri = URI(raw.trim())
        val scheme = uri.scheme?.lowercase()
        if (scheme == "https" || scheme == "http") uri.toString() else null
    }.getOrNull()

    private fun stableId(seed: String): String {
        var h = 0x811c9dc5.toInt()
        for (ch in seed) {
            h = h xor ch.code
            h *= 0x01000193
        }
        return "aid-${(h.toLong() and 0xffffffffL).toString(36)}"
    }

    private fun parseRssDateToIso(raw: String): String {
        val nowIso = AiDoomEngine.formatIsoUtc(System.currentTimeMillis())
        if (raw.isBlank()) return nowIso
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss z",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
        )
        for (pattern in patterns) {
            val date = runCatching {
                SimpleDateFormat(pattern, Locale.US).parse(raw.trim())
            }.getOrNull()
            if (date != null) return AiDoomEngine.formatIsoUtc(date.time)
        }
        return nowIso
    }
}
