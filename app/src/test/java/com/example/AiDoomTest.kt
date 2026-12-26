package com.example

import com.example.data.AiDoomCategory
import com.example.data.AiDoomEngine
import com.example.data.AiDoomItem
import com.example.data.AiDoomSeverity
import com.example.data.AiDoomSourceKind
import com.example.data.OmnibarSearchEngine
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiDoomTest {

    @Test
    fun `refreshes hourly`() {
        assertEquals(3_600_000L, AiDoomEngine.REFRESH_INTERVAL_MS)
    }

    @Test
    fun `filters for negative AI headlines only`() {
        assertTrue(AiDoomEngine.isNegativeAiHeadline("Tech giant announces mass AI layoffs across Europe"))
        assertTrue(AiDoomEngine.isNegativeAiHeadline("New deepfake voice scam targets bank customers"))
        assertFalse(AiDoomEngine.isNegativeAiHeadline("AI startup launches cute new photo filter for cats"))
        assertFalse(AiDoomEngine.isNegativeAiHeadline("Local bakery opens after flood"))
    }

    @Test
    fun `classifies categories and scores severity accurately`() {
        assertEquals(
            AiDoomCategory.JOBS,
            AiDoomEngine.classifyCategory("Company plans AI layoffs affecting 2000 workers", AiDoomSourceKind.NEWS),
        )
        assertEquals(
            AiDoomCategory.SCAMS,
            AiDoomEngine.classifyCategory("Voice clone deepfake scam steals millions", AiDoomSourceKind.NEWS),
        )
        assertEquals(
            AiDoomCategory.LAW,
            AiDoomEngine.classifyCategory("EU court lawsuit over AI copyright", AiDoomSourceKind.NEWS),
        )
        assertEquals(
            AiDoomCategory.SOCIAL,
            AiDoomEngine.classifyCategory("People angry about AI slop everywhere", AiDoomSourceKind.REDDIT),
        )
        assertEquals(
            AiDoomCategory.SAFETY,
            AiDoomEngine.classifyCategory("Major AI model security flaw exposed", AiDoomSourceKind.NEWS),
        )

        assertEquals(AiDoomSeverity.CRITICAL, AiDoomEngine.scoreSeverity("AI ransomware breach hits hospital"))
        assertEquals(AiDoomSeverity.HIGH, AiDoomEngine.scoreSeverity("Deepfake fraud warning issued"))
        assertEquals(AiDoomSeverity.WATCH, AiDoomEngine.scoreSeverity("Experts raise concerns over AI slop"))
    }

    @Test
    fun `computes threat level and formats relative timestamps`() {
        val quiet = AiDoomEngine.computeThreatLevel(emptyList())
        assertEquals(4, quiet.level)

        val sample = (0 until 8).map { i ->
            AiDoomItem(
                id = "id-$i",
                title = "AI breach ransomware attack $i",
                originalTitle = null,
                sourceLang = "en",
                translated = false,
                url = "https://example.com/$i",
                source = "News",
                sourceKind = AiDoomSourceKind.NEWS,
                region = "Global",
                flag = "🌍",
                category = AiDoomCategory.SAFETY,
                severity = AiDoomSeverity.CRITICAL,
                publishedAt = "2026-12-26T18:00:00.000Z",
            )
        }
        val severe = AiDoomEngine.computeThreatLevel(sample)
        assertEquals(1, severe.level)
        assertTrue(severe.score >= 78)

        val base = AiDoomEngine.parseIsoMillis("2026-12-26T19:00:00.000Z")!!
        assertEquals("15m ago", AiDoomEngine.formatTimeAgo("2026-12-26T18:45:00.000Z", base))
        assertEquals("3h ago", AiDoomEngine.formatTimeAgo("2026-12-26T16:00:00.000Z", base))
        assertEquals("42m", AiDoomEngine.formatNextScan("2026-12-26T19:42:00.000Z", base))
    }

    @Test
    fun `parses server payload and formats chat share message`() {
        val raw = JSONObject(
            """
            {
              "items": [
                {
                  "id": "aid-1",
                  "title": "Deepfake scam hits Lisbon",
                  "originalTitle": "Burla com deepfake em Lisboa",
                  "sourceLang": "pt",
                  "translated": true,
                  "url": "https://example.pt/story",
                  "source": "Público",
                  "sourceKind": "news",
                  "region": "PT / BR",
                  "flag": "🇵🇹",
                  "category": "scams",
                  "severity": "high",
                  "publishedAt": "2026-12-26T18:30:00.000Z"
                }
              ],
              "fetchedAt": "2026-12-26T18:45:00.000Z",
              "nextUpdateAt": "2026-12-26T19:45:00.000Z",
              "translatedCount": 1,
              "regionCount": 1,
              "threat": {
                "level": 3,
                "label": "GUARDED",
                "score": 40,
                "summary": "Steady stream of lawsuits, scams, and AI hiccups."
              },
              "sourcesOk": 10,
              "sourcesTotal": 11
            }
            """.trimIndent()
        )
        val payload = AiDoomEngine.parsePayload(raw)
        assertEquals(1, payload.items.size)
        assertEquals(1, payload.translatedCount)
        assertEquals(3, payload.threat.level)
        assertEquals("GUARDED", payload.threat.label)

        val item = payload.items.first()
        val msg = AiDoomEngine.buildShareToChatMessage(item)
        assertTrue(msg.contains("[EN ← PT]"))
        assertTrue(msg.contains("Deepfake scam hits Lisbon"))
        assertTrue(msg.contains("https://example.pt/story"))
    }

    @Test
    fun `omnibar matches AI World Domination tab`() {
        val matches = OmnibarSearchEngine.searchLocal("domination", emptyList())
        assertTrue(matches.tabs.any { it.id == "ai_doom" })
    }
}
