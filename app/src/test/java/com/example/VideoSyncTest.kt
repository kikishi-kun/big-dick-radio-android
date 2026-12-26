package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.StudioDatabase
import com.example.data.StudioRepository
import com.example.data.SupabaseClient
import com.example.ui.StudioUiState
import com.example.ui.VideoPlaybackSync
import com.example.ui.components.VideoSourceParser
import com.example.ui.components.VideoSourceType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideoSyncTest {

    @Test
    fun uiState_defaultsToAutoplayEnabled() {
        val state = StudioUiState()
        assertTrue(state.isVideoPlaying)
    }

    @Test
    fun parseSnapshot_extractsSeparateNowPlayingAndPlaybackMetadata() {
        val snapshotJson = JSONObject()
            .put("me", JSONObject().put("userId", "u1").put("approved", true))
            .put(
                "now_playing",
                JSONObject()
                    .put("id", "q-now")
                    .put("title", "Live Synthwave Set")
                    .put("url", "https://www.youtube.com/watch?v=4xDzrJKXOOY")
                    .put("status", "playing")
                    .put("played_at", "2026-12-24T15:00:00.000Z"),
            )
            .put(
                "queue",
                JSONArray().put(
                    JSONObject()
                        .put("id", "q-next")
                        .put("title", "Up Next Video")
                        .put("url", "https://www.youtube.com/watch?v=jfKfPfyJRdk")
                        .put("status", "queued"),
                ),
            )

        val parsed = SupabaseClient.parseSnapshot(snapshotJson)
        assertEquals("q-now", parsed.nowPlayingId)
        assertNotNull(parsed.playbackSync)
        assertEquals("q-now", parsed.playbackSync?.remoteQueueId)
        assertEquals("https://www.youtube.com/watch?v=4xDzrJKXOOY", parsed.playbackSync?.url)
        assertNotNull(parsed.playbackSync?.startedAtMs)
        assertFalse(parsed.playbackSync?.isPaused ?: true)
    }

    @Test
    fun parseSnapshot_extractsExplicitPlaybackPositionAndPausedState() {
        val snapshotJson = JSONObject()
            .put("me", JSONObject().put("userId", "u1").put("approved", true))
            .put(
                "queue",
                JSONArray().put(
                    JSONObject()
                        .put("id", "q-1")
                        .put("title", "Demo Clip")
                        .put("url", "https://example.com/clip.mp4")
                        .put("status", "playing")
                        .put("position_sec", 42)
                        .put("is_paused", true),
                ),
            )

        val parsed = SupabaseClient.parseSnapshot(snapshotJson)
        assertEquals("q-1", parsed.nowPlayingId)
        assertEquals(42L, parsed.playbackSync?.explicitPositionSec)
        assertTrue(parsed.playbackSync?.isPaused == true)
    }

    @Test
    fun parseSnapshot_normalizesPartyStateWebUrlAndRejectsUnsafeUrls() {
        val valid = SupabaseClient.parseSnapshot(
            JSONObject()
                .put("me", JSONObject().put("userId", "u1").put("approved", true))
                .put(
                    "party_state",
                    JSONObject()
                        .put("party_mode", false)
                        .put("web_url", "https://radio.example.com///"),
                )
        )
        assertEquals("https://radio.example.com", valid.party?.webUrl)

        val unsafe = SupabaseClient.parseSnapshot(
            JSONObject()
                .put("me", JSONObject().put("userId", "u1").put("approved", true))
                .put(
                    "party_state",
                    JSONObject()
                        .put("party_mode", false)
                        .put("web_url", "http://evil.example"),
                )
        )
        assertNull(unsafe.party?.webUrl)
    }

    @Test
    fun applyRemoteSnapshot_mergesSeparateNowPlayingIntoRoomAndSelectsIt() = runTest {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            StudioDatabase::class.java,
        ).allowMainThreadQueries().build()

        try {
            val repo = StudioRepository(db.studioDao())
            val snapshotJson = JSONObject()
                .put("me", JSONObject().put("userId", "u1").put("approved", true))
                .put(
                    "profiles",
                    JSONArray().put(JSONObject().put("id", "u1").put("display_name", "Rafael")),
                )
                .put(
                    "now_playing",
                    JSONObject()
                        .put("id", "q-playing")
                        .put("title", "Currently Playing Everywhere")
                        .put("url", "https://www.youtube.com/watch?v=4xDzrJKXOOY")
                        .put("added_by", "u1")
                        .put("status", "playing")
                        .put("played_at", "2026-12-24T15:00:00.000Z"),
                )
                .put(
                    "queue",
                    JSONArray().put(
                        JSONObject()
                            .put("id", "q-queued")
                            .put("title", "Queued Next")
                            .put("url", "https://www.youtube.com/watch?v=jfKfPfyJRdk")
                            .put("added_by", "u1")
                            .put("status", "queued")
                            .put("score", 99),
                    ),
                )

            val maps = repo.applyRemoteSnapshot(SupabaseClient.parseSnapshot(snapshotJson), "u1")
            val queue = repo.queueItems.first()
            val room = repo.roomState.first()

            assertEquals(2, queue.size)
            assertNotNull(maps.playingLocalId)
            assertEquals(maps.playingLocalId, room.currentQueueId)
            val currentItem = queue.find { it.id == room.currentQueueId }
            assertEquals("Currently Playing Everywhere", currentItem?.title)
            assertEquals("q-playing", maps.queueLocalToRemote[room.currentQueueId])
        } finally {
            db.close()
        }
    }

    @Test
    fun applyRemoteSnapshot_doesNotDuplicateWhenNowPlayingAlsoInQueue() = runTest {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            StudioDatabase::class.java,
        ).allowMainThreadQueries().build()

        try {
            val repo = StudioRepository(db.studioDao())
            val playingObj = JSONObject()
                .put("id", "q-playing")
                .put("title", "Shared Room Video")
                .put("url", "https://www.youtube.com/watch?v=4xDzrJKXOOY")
                .put("added_by", "u1")
                .put("status", "playing")
            val snapshotJson = JSONObject()
                .put("me", JSONObject().put("userId", "u1").put("approved", true))
                .put("now_playing", playingObj)
                .put("queue", JSONArray().put(playingObj))

            repo.applyRemoteSnapshot(SupabaseClient.parseSnapshot(snapshotJson), "u1")
            val queue = repo.queueItems.first()
            assertEquals(1, queue.size)
        } finally {
            db.close()
        }
    }

    @Test
    fun videoPlaybackSync_computesElapsedSecondsSafely() {
        val sync = VideoPlaybackSync(
            playbackKey = "q1|url|100000",
            remoteQueueId = "q1",
            startedAtMs = 100_000L,
            isRemotelyActive = true,
        )
        assertEquals(45L, sync.computeTargetPositionSeconds(145_000L))
        assertEquals(0L, sync.computeTargetPositionSeconds(95_000L))

        val explicit = sync.copy(explicitPositionSec = 123L)
        assertEquals(123L, explicit.computeTargetPositionSeconds(500_000L))
    }

    @Test
    fun videoSourceParser_buildsAutoplayAndSyncHtml() {
        val yt = VideoSourceParser.parse("https://youtu.be/4xDzrJKXOOY", "com.example.radio")
        assertEquals(VideoSourceType.YOUTUBE, yt.type)
        assertEquals("https://com.example.radio/", yt.baseOrigin)
        assertTrue(yt.embedUrl!!.contains("autoplay=1"))
        assertTrue(yt.embedUrl!!.contains("playsinline=1"))
        assertTrue(yt.embedUrl!!.contains("controls=1"))
        assertTrue(yt.embedUrl!!.contains("fs=1"))
        assertTrue(yt.embedUrl!!.contains("enablejsapi=1"))
        assertTrue(yt.embedUrl!!.contains("origin=https%3A%2F%2Fcom.example.radio"))
        assertTrue(yt.embedUrl!!.contains("widget_referrer=https%3A%2F%2Fcom.example.radio"))
        assertFalse(yt.embedUrl!!.contains("origin=https%3A%2F%2Fwww.youtube.com"))
        assertTrue(VideoSourceParser.buildTimedEmbedUrl(yt, 75L).contains("&start=75"))

        val html = VideoSourceParser.buildEmbedHtml(yt, startSeconds = 75L)
        assertTrue(html.contains("var initialStartSec = 75;"))
        assertTrue(html.contains("window.__studioSyncTime"))
        assertTrue(html.contains("window.__studioUnmute"))
        assertTrue(html.contains("https://www.youtube.com/iframe_api"))
        assertTrue(html.contains("strict-origin-when-cross-origin"))

        val vimeo = VideoSourceParser.parse("https://vimeo.com/123456789")
        assertTrue(VideoSourceParser.buildTimedEmbedUrl(vimeo, 35L).endsWith("#t=35s"))

        val twitch = VideoSourceParser.parse("https://www.twitch.tv/videos/987654321")
        assertTrue(VideoSourceParser.buildTimedEmbedUrl(twitch, 3665L).contains("&time=1h1m5s"))
    }

    @Test
    fun shouldAllowInlineNavigation_blocksYouTubeWatchPagesInMainFrame() {
        assertTrue(
            VideoSourceParser.shouldAllowInlineNavigation(
                targetUrl = "https://www.youtube.com/embed/4xDzrJKXOOY?autoplay=1",
                isMainFrame = true,
                sourceType = VideoSourceType.YOUTUBE,
            ),
        )
        assertTrue(
            VideoSourceParser.shouldAllowInlineNavigation(
                targetUrl = "https://www.youtube.com/watch?v=4xDzrJKXOOY",
                isMainFrame = false,
                sourceType = VideoSourceType.YOUTUBE,
            ),
        )
        assertFalse(
            VideoSourceParser.shouldAllowInlineNavigation(
                targetUrl = "https://www.youtube.com/watch?v=4xDzrJKXOOY",
                isMainFrame = true,
                sourceType = VideoSourceType.YOUTUBE,
            ),
        )
        assertFalse(
            VideoSourceParser.shouldAllowInlineNavigation(
                targetUrl = "https://m.youtube.com/watch?v=4xDzrJKXOOY",
                isMainFrame = true,
                sourceType = VideoSourceType.YOUTUBE,
            ),
        )
        assertFalse(
            VideoSourceParser.shouldAllowInlineNavigation(
                targetUrl = "https://youtu.be/4xDzrJKXOOY",
                isMainFrame = true,
                sourceType = VideoSourceType.YOUTUBE,
            ),
        )
    }
}
