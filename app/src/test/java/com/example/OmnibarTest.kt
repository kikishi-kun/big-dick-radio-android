package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.OmnibarSearchEngine
import com.example.data.StudioCatalog
import com.example.data.YouTubeSearchVideo
import com.example.ui.OmnibarSearchState
import com.example.ui.components.HeaderOmnibarPill
import com.example.ui.components.OmnibarSearchOverlay
import com.example.ui.components.VideoSourceType
import com.example.ui.theme.BbcRadio2Theme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OmnibarTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun detectMediaLink_parsesSupportedUrlsAndRejectsPlainText() {
        val yt = OmnibarSearchEngine.detectMediaLink("https://www.youtube.com/watch?v=CCHdMIEGaaM")
        assertNotNull(yt)
        assertEquals(VideoSourceType.YOUTUBE, yt?.sourceType)
        assertEquals("https://i.ytimg.com/vi/CCHdMIEGaaM/mqdefault.jpg", yt?.thumbnailUrl)

        val shortYt = OmnibarSearchEngine.detectMediaLink("https://youtu.be/4xDzrJKXOOY")
        assertEquals(VideoSourceType.YOUTUBE, shortYt?.sourceType)

        val vimeo = OmnibarSearchEngine.detectMediaLink("https://vimeo.com/123456789")
        assertEquals(VideoSourceType.VIMEO, vimeo?.sourceType)

        val twitch = OmnibarSearchEngine.detectMediaLink("https://www.twitch.tv/asmongold")
        assertEquals(VideoSourceType.TWITCH, twitch?.sourceType)

        assertNull(OmnibarSearchEngine.detectMediaLink("daft punk live"))
        assertNull(OmnibarSearchEngine.detectMediaLink("   "))
    }

    @Test
    fun searchLocal_filtersStationsTabsAndDetectsUrls() {
        val urlRes = OmnibarSearchEngine.searchLocal(
            "https://www.youtube.com/watch?v=CCHdMIEGaaM",
            StudioCatalog.BUILTIN_STATIONS,
        )
        assertNotNull(urlRes.mediaLink)
        assertTrue(urlRes.stations.isEmpty())
        assertTrue(urlRes.tabs.isEmpty())

        val rfm = OmnibarSearchEngine.searchLocal("rfm", StudioCatalog.BUILTIN_STATIONS)
        assertNull(rfm.mediaLink)
        assertTrue(rfm.stations.any { it.id == "rfm" })

        val cunty = OmnibarSearchEngine.searchLocal("cuntybets", StudioCatalog.BUILTIN_STATIONS)
        assertTrue(cunty.tabs.any { it.id == "cuntybets" })

        val soccer = OmnibarSearchEngine.searchLocal("soccer", StudioCatalog.BUILTIN_STATIONS)
        assertTrue(soccer.tabs.any { it.id == "cuntybets" })

        val rumble = OmnibarSearchEngine.searchLocal("rumble", StudioCatalog.BUILTIN_STATIONS)
        assertTrue(rumble.tabs.isEmpty())
    }

    @Test
    fun parsers_handleBackendSuggestAndInnerTubePayloads() {
        val backendJson = """
            {
              "query": "daft punk",
              "suggestions": ["daft punk live", "Daft Punk Live", "daft punk get lucky"],
              "videos": [
                {
                  "videoId": "CCHdMIEGaaM",
                  "url": "https://www.youtube.com/watch?v=CCHdMIEGaaM",
                  "title": "Daft Punk - Get Lucky",
                  "channel": "Daft Punk",
                  "duration": "4:08",
                  "isLive": false,
                  "views": "60M views",
                  "thumbnail": "https://i.ytimg.com/vi/CCHdMIEGaaM/mqdefault.jpg"
                },
                {
                  "videoId": "bad",
                  "title": "Should be ignored"
                }
              ]
            }
        """.trimIndent()
        val parsedBackend = OmnibarSearchEngine.parseBackendResponse(backendJson)
        assertEquals("daft punk", parsedBackend.query)
        assertEquals(listOf("daft punk live", "daft punk get lucky"), parsedBackend.suggestions)
        assertEquals(1, parsedBackend.videos.size)
        assertEquals("4:08", parsedBackend.videos[0].duration)

        val suggestRaw = """["daft", ["Daft Punk", "daft punk", "daft punk one more time", ""]]"""
        assertEquals(
            listOf("Daft Punk", "daft punk one more time"),
            OmnibarSearchEngine.parseSuggestResponse(suggestRaw, limit = 5),
        )
        assertTrue(OmnibarSearchEngine.parseSuggestResponse("not-json").isEmpty())

        val innerTubeJson = """
            {
              "contents": {
                "twoColumnSearchResultsRenderer": {
                  "primaryContents": {
                    "sectionListRenderer": {
                      "contents": [
                        {
                          "itemSectionRenderer": {
                            "contents": [
                              {
                                "videoRenderer": {
                                  "videoId": "CCHdMIEGaaM",
                                  "title": { "runs": [{ "text": "Daft Punk" }, { "text": " - Get Lucky" }] },
                                  "ownerText": { "runs": [{ "text": "Daft Punk" }] },
                                  "lengthText": { "simpleText": "4:08" },
                                  "shortViewCountText": { "simpleText": "60M views" }
                                }
                              },
                              {
                                "videoRenderer": {
                                  "videoId": "CCHdMIEGaaM",
                                  "title": { "simpleText": "Duplicate" }
                                }
                              },
                              {
                                "videoRenderer": {
                                  "videoId": "rFZHOHl-L8A",
                                  "title": { "simpleText": "lofi hip hop radio" },
                                  "longBylineText": { "runs": [{ "text": "Lofi Girl" }] },
                                  "badges": [{ "metadataBadgeRenderer": { "style": "BADGE_STYLE_TYPE_LIVE_NOW" } }],
                                  "viewCountText": { "runs": [{ "text": "5,753 watching" }] }
                                }
                              }
                            ]
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val parsedTube = OmnibarSearchEngine.parseInnerTubeSearchResponse(innerTubeJson, limit = 6)
        assertEquals(2, parsedTube.size)
        assertEquals("Daft Punk - Get Lucky", parsedTube[0].title)
        assertFalse(parsedTube[0].isLive)
        assertEquals("4:08", parsedTube[0].duration)
        assertTrue(parsedTube[1].isLive)
        assertNull(parsedTube[1].duration)
        assertEquals("5,753 watching", parsedTube[1].views)
    }

    @Test
    fun headerOmnibarPill_rendersAndHandlesClick() {
        var clicked = false
        composeRule.setContent {
            BbcRadio2Theme {
                HeaderOmnibarPill(onClick = { clicked = true })
            }
        }
        composeRule.onNodeWithTag("header_omnibar_pill").assertIsDisplayed().performClick()
        assertTrue(clicked)
    }

    @Test
    fun omnibarOverlay_rendersSuggestionsVideosBadgesAndTriggersActions() {
        var pickedSuggestion = ""
        var playedVideoId: String? = null
        var queuedVideoId: String? = null
        val videos = listOf(
            YouTubeSearchVideo(
                videoId = "CCHdMIEGaaM",
                url = "https://www.youtube.com/watch?v=CCHdMIEGaaM",
                title = "Daft Punk - Get Lucky",
                channel = "Daft Punk",
                duration = "4:08",
                isLive = false,
                views = "60M views",
                thumbnailUrl = "https://i.ytimg.com/vi/CCHdMIEGaaM/mqdefault.jpg",
            ),
            YouTubeSearchVideo(
                videoId = "rFZHOHl-L8A",
                url = "https://www.youtube.com/watch?v=rFZHOHl-L8A",
                title = "Lofi Hip Hop Radio",
                channel = "Lofi Girl",
                duration = null,
                isLive = true,
                views = "5,753 watching",
                thumbnailUrl = "https://i.ytimg.com/vi/rFZHOHl-L8A/mqdefault.jpg",
            ),
        )
        composeRule.setContent {
            BbcRadio2Theme {
                OmnibarSearchOverlay(
                    omnibarState = OmnibarSearchState(
                        query = "daft punk",
                        suggestions = listOf("daft punk live"),
                        videos = videos,
                        queuedVideoIds = setOf("rFZHOHl-L8A"),
                    ),
                    stations = StudioCatalog.BUILTIN_STATIONS,
                    activeStationId = null,
                    onQueryChange = {},
                    onSubmitQuery = {},
                    onPickSuggestion = { pickedSuggestion = it },
                    onClear = {},
                    onPlayVideo = { _, _, _, vid -> playedVideoId = vid },
                    onQueueVideo = { _, _, _, vid -> queuedVideoId = vid },
                    onPlayStation = {},
                    onSelectTab = {},
                    onClose = {},
                )
            }
        }

        composeRule.onNodeWithTag("omnibar_suggestion_0").assertIsDisplayed().performClick()
        assertEquals("daft punk live", pickedSuggestion)

        composeRule.onNodeWithText("Daft Punk - Get Lucky").assertIsDisplayed()
        composeRule.onNodeWithText("4:08").assertIsDisplayed()
        composeRule.onNodeWithText("LIVE").assertIsDisplayed()
        composeRule.onNodeWithText("Queued").assertIsDisplayed()

        composeRule.onNodeWithTag("omnibar_play_CCHdMIEGaaM").performClick()
        assertEquals("CCHdMIEGaaM", playedVideoId)

        composeRule.onNodeWithTag("omnibar_queue_CCHdMIEGaaM").performClick()
        assertEquals("CCHdMIEGaaM", queuedVideoId)
    }

    @Test
    fun omnibarOverlay_showsDetectedMediaLinkCardWithPlayAndQueueActions() {
        var playedUrl: String? = null
        var queuedUrl: String? = null
        composeRule.setContent {
            BbcRadio2Theme {
                OmnibarSearchOverlay(
                    omnibarState = OmnibarSearchState(
                        query = "https://www.youtube.com/watch?v=CCHdMIEGaaM",
                    ),
                    stations = StudioCatalog.BUILTIN_STATIONS,
                    activeStationId = null,
                    onQueryChange = {},
                    onSubmitQuery = {},
                    onPickSuggestion = {},
                    onClear = {},
                    onPlayVideo = { _, url, _, _ -> playedUrl = url },
                    onQueueVideo = { _, url, _, _ -> queuedUrl = url },
                    onPlayStation = {},
                    onSelectTab = {},
                    onClose = {},
                )
            }
        }

        composeRule.onNodeWithTag("omnibar_link_card").assertIsDisplayed()
        composeRule.onNodeWithTag("omnibar_link_play_now").performClick()
        assertEquals("https://www.youtube.com/watch?v=CCHdMIEGaaM", playedUrl)
        composeRule.onNodeWithTag("omnibar_link_queue").performClick()
        assertEquals("https://www.youtube.com/watch?v=CCHdMIEGaaM", queuedUrl)
    }
}
