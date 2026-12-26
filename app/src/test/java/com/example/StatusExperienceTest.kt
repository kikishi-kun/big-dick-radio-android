package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.data.ActivitySessionEntity
import com.example.data.FrequentStatusItem
import com.example.data.RemoteActivityStat
import com.example.data.RoomStateEntity
import com.example.data.RoomStatusEntity
import com.example.data.RoomStatusItem
import com.example.data.RoomUser
import com.example.data.StatusDraftResult
import com.example.data.StudioCatalog
import com.example.data.SupabaseClient
import com.example.ui.StudioUiState
import com.example.ui.components.DiscordPresenceBar
import com.example.ui.components.StatusManagerSheetContent
import com.example.ui.components.StatusPickerSheetContent
import com.example.ui.theme.BbcRadio2Theme
import org.json.JSONArray
import org.junit.Assert.assertEquals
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
class StatusExperienceTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun defaultCatalog_has100UniqueStatusesIncludingCoreIds() {
        val statuses = StudioCatalog.DEFAULT_ROOM_STATUSES
        assertEquals(100, statuses.size)
        assertEquals(100, statuses.map { it.id }.toSet().size)
        val ids = statuses.map { it.id }.toSet()
        assertTrue(ids.contains("big_dick"))
        assertTrue(ids.contains("snacking"))
        assertTrue(ids.contains("cafe"))
    }

    @Test
    fun activityOf_resolvesEditedRemovedAndCustomStatuses() {
        val catalog = listOf(
            RoomStatusItem("snacking", "Late snacking", "🍕", "Food & drink", 0, removed = false),
            RoomStatusItem("legacy_one", "Old status", "🕰️", "Archive", 1, removed = true),
        )
        val edited = StudioCatalog.activityOf("snacking", catalog)
        assertEquals("Late snacking", edited.label)
        assertEquals("🍕", edited.emoji)

        val removed = StudioCatalog.activityOf("legacy_one", catalog)
        assertEquals("Old status", removed.label)
        assertEquals("🕰️", removed.emoji)

        val custom = StudioCatalog.activityOf("Walking the dog", catalog)
        assertEquals("Walking the dog", custom.id)
        assertEquals("Walking the dog", custom.label)
    }

    @Test
    fun groupFilterAndExactMatch_handleDiacriticsEmojiAndRemovedRows() {
        val catalog = listOf(
            RoomStatusItem("cafe", "Café", "☕", "Food & drink", 10, removed = false),
            RoomStatusItem("gaming", "Gaming", "🎮", "Screen time", 0, removed = false),
            RoomStatusItem("hidden", "Café secret", "🙈", "Hidden", 20, removed = true),
        )

        val groups = StudioCatalog.groupRoomStatuses(catalog)
        assertEquals(listOf("Screen time", "Food & drink"), groups.map { it.label })

        val byDiacritic = StudioCatalog.filterRoomStatuses(catalog, "cafe")
        assertEquals(listOf("cafe"), byDiacritic.map { it.id })

        val byEmoji = StudioCatalog.filterRoomStatuses(catalog, "☕")
        assertEquals(listOf("cafe"), byEmoji.map { it.id })

        assertEquals("cafe", StudioCatalog.findExactStatusMatch(catalog, "CAFÉ")?.id)
        assertEquals("cafe", StudioCatalog.findExactStatusMatch(catalog, "cafe")?.id)
        assertNull(StudioCatalog.findExactStatusMatch(catalog, "Café secret"))
        assertNull(StudioCatalog.findExactStatusMatch(catalog, "Caf"))
    }

    @Test
    fun rankFrequentStatuses_filtersUserOrdersExcludesRemovedAndKeepsCustom() {
        val catalog = listOf(
            RoomStatusItem("snacking", "Snacking", "🍿", "Food & drink", 0, removed = false),
            RoomStatusItem("cafe", "Café", "☕", "Food & drink", 1, removed = false),
            RoomStatusItem("removed_item", "Removed", "🚫", "Other", 2, removed = true),
        )
        val stats = listOf(
            RemoteActivityStat("u1", "removed_item", seconds = 9999, sessions = 50, longestSeconds = 999),
            RemoteActivityStat("u2", "cafe", seconds = 9999, sessions = 99, longestSeconds = 999),
            RemoteActivityStat("u1", "snacking", seconds = 200, sessions = 5, longestSeconds = 100),
            RemoteActivityStat("u1", "My custom vibe", seconds = 400, sessions = 5, longestSeconds = 200),
            RemoteActivityStat("u1", "cafe", seconds = 1200, sessions = 2, longestSeconds = 600),
            RemoteActivityStat("u1", "zero_sess", seconds = 50, sessions = 0, longestSeconds = 50),
        )

        val ranked = StudioCatalog.rankFrequentStatuses(stats, userId = "u1", catalog = catalog)
        assertEquals(listOf("My custom vibe", "snacking", "cafe"), ranked.map { it.id })
        assertTrue(ranked[0].isCustom)
        assertEquals("🍿", ranked[1].emoji)
        assertEquals(5L, ranked[1].sessions)
    }

    @Test
    fun makeStatusId_and_validateStatusDraft_enforceLimitsAndDefaults() {
        val existing = setOf("Chill", "Chill (2)")
        assertEquals("Chill (3)", StudioCatalog.makeStatusId("Chill", existing))

        val longLabel = "A".repeat(45)
        val longId = StudioCatalog.makeStatusId(longLabel, setOf("A".repeat(40)))
        assertEquals(40, longId.length)
        assertTrue(longId.endsWith(" (2)"))

        assertTrue(StudioCatalog.validateStatusDraft("   ", "✨", "Custom") is StatusDraftResult.Invalid)
        assertTrue(StudioCatalog.validateStatusDraft(longLabel, "✨", "Custom") is StatusDraftResult.Invalid)
        assertTrue(StudioCatalog.validateStatusDraft("Ok", "x".repeat(17), "Custom") is StatusDraftResult.Invalid)
        assertTrue(StudioCatalog.validateStatusDraft("Ok", "✨", "g".repeat(41)) is StatusDraftResult.Invalid)

        val valid = StudioCatalog.validateStatusDraft("  Reading manga  ", "  ", "  ") as StatusDraftResult.Valid
        assertEquals("Reading manga", valid.label)
        assertEquals("✨", valid.emoji)
        assertEquals("Custom", valid.groupLabel)
    }

    @Test
    fun formatCompactClock_and_statusCommentary_coverBigDickAndLegacyId() {
        assertEquals("00:00", StudioCatalog.formatCompactClock(-5))
        assertEquals("04:09", StudioCatalog.formatCompactClock(249))
        assertEquals("1:05:03", StudioCatalog.formatCompactClock(3903))

        assertNotNull(StudioCatalog.statusCommentary("big_dick", 60))
        assertNotNull(StudioCatalog.statusCommentary("locked_in", 60))
        assertEquals(
            StudioCatalog.statusCommentary("big_dick", 60),
            StudioCatalog.statusCommentary("locked_in", 60),
        )
    }

    @Test
    fun supabaseParsers_parseRoomStatusesAndActivityStats() {
        val statusesJson = JSONArray(
            """
            [
              {"id":"snacking","label":"Snacking","emoji":"🍿","group_label":"Food & drink","sort_order":4,"removed":false},
              {"id":"custom_1","label":"Custom","emoji":"","groupLabel":"","sortOrder":9,"removed":true},
              {"id":"","label":"Missing id"}
            ]
            """.trimIndent(),
        )
        val statuses = SupabaseClient.parseRoomStatuses(statusesJson)
        assertEquals(2, statuses.size)
        assertEquals("snacking", statuses[0].id)
        assertEquals("Food & drink", statuses[0].groupLabel)
        assertEquals(4, statuses[0].sortOrder)
        assertEquals(false, statuses[0].removed)
        assertEquals("✨", statuses[1].emoji)
        assertEquals("Custom", statuses[1].groupLabel)
        assertEquals(true, statuses[1].removed)

        val statsJson = JSONArray(
            """
            [
              {"user_id":"u1","activity":"snacking","seconds":300,"sessions":4,"longest_seconds":120},
              {"userId":"u2","activity":"cafe","seconds":90,"sessions":1,"longestSeconds":90},
              {"user_id":"u1","activity":""}
            ]
            """.trimIndent(),
        )
        val stats = SupabaseClient.parseActivityStats(statsJson)
        assertEquals(2, stats.size)
        assertEquals("u1", stats[0].userId)
        assertEquals(4L, stats[0].sessions)
        assertEquals(120L, stats[0].longestSeconds)
        assertEquals("u2", stats[1].userId)
        assertEquals(90L, stats[1].longestSeconds)
    }

    @Test
    fun discordPresenceBar_opensSheetWhenClickingAnywhereOnUserCard() {
        val now = 1_000_000L
        var myClicks = 0
        var otherClicks = 0
        val mySession = ActivitySessionEntity(
            id = 1L,
            userId = RoomUser.RAFAEL.id,
            activityId = "snacking",
            startedAt = now - 65_000L,
            endedAt = null,
        )
        val otherSession = ActivitySessionEntity(
            id = 2L,
            userId = RoomUser.TEXAS.id,
            activityId = "cafe",
            startedAt = now - 125_000L,
            endedAt = null,
        )
        val state = StudioUiState(
            roomState = RoomStateEntity(activeUserId = RoomUser.RAFAEL.id),
            activeUserIdVerified = RoomUser.RAFAEL.id,
            nowMs = now,
            activitySessions = listOf(mySession, otherSession),
            roomStatuses = listOf(
                RoomStatusEntity("snacking", "Snacking", "🍿", "Food & drink", 0),
                RoomStatusEntity("cafe", "Café", "☕", "Food & drink", 1),
            ),
            roomStatusesSynced = true,
        )

        composeRule.setContent {
            BbcRadio2Theme {
                DiscordPresenceBar(
                    state = state,
                    onOpenMyStatusSheet = { myClicks += 1 },
                    onOpenOtherStatusSheet = { otherClicks += 1 },
                )
            }
        }

        // Clicking username opens my status picker.
        composeRule.onNodeWithText("rafael967").performClick()
        assertEquals(1, myClicks)

        // Clicking existing status text also opens my status picker.
        composeRule.onNodeWithText("🍿 Snacking").performClick()
        assertEquals(2, myClicks)

        // Clicking active roommate card opens member sheet.
        composeRule.onNodeWithTag("other_user_status_card").performClick()
        assertEquals(1, otherClicks)
    }

    @Test
    fun statusPickerSheetContent_showsMostUsedSupportsCustomAndClearsActive() {
        var selected: String? = null
        var cleared = false
        val catalog = listOf(
            RoomStatusItem("snacking", "Snacking", "🍿", "Food & drink", 0),
            RoomStatusItem("snack_prep", "Snack prep", "🥪", "Food & drink", 1),
            RoomStatusItem("cafe", "Café", "☕", "Food & drink", 2),
        )
        val frequent = listOf(
            FrequentStatusItem("snacking", "Snacking", "🍿", sessions = 7, seconds = 900, isCustom = false),
        )
        val current = ActivitySessionEntity(
            id = 3L,
            userId = RoomUser.RAFAEL.id,
            activityId = "snacking",
            startedAt = 1000L,
            endedAt = null,
        )

        composeRule.setContent {
            BbcRadio2Theme {
                StatusPickerSheetContent(
                    allStatuses = catalog,
                    frequentStatuses = frequent,
                    currentSession = current,
                    nowMs = 61_000L,
                    onSelectStatus = { selected = it },
                    onClearStatus = { cleared = true },
                    onOpenStats = {},
                    onOpenStatusManager = {},
                )
            }
        }

        composeRule.onNodeWithTag("most_used_statuses_section").assertIsDisplayed()

        // Partial match still offers custom status option.
        composeRule.onNodeWithTag("status_search_input").performTextInput("Snack")
        composeRule.onNodeWithTag("custom_status_button").assertIsDisplayed().performClick()
        assertEquals("Snack", selected)

        // Zero matches also offers custom status option.
        composeRule.onNodeWithTag("status_search_input").performTextClearance()
        composeRule.onNodeWithTag("status_search_input").performTextInput("Stargazing")
        composeRule.onNodeWithTag("custom_status_button").assertIsDisplayed().performClick()
        assertEquals("Stargazing", selected)

        // Clear button ends active status.
        composeRule.onNodeWithTag("clear_status_button").performClick()
        assertTrue(cleared)
    }

    @Test
    fun statusManagerSheetContent_filtersAddsEditsAndRemovesStatuses() {
        var added: Triple<String, String, String>? = null
        var updated: Pair<String, String>? = null
        var removedId: String? = null
        val catalog = listOf(
            RoomStatusItem("snacking", "Snacking", "🍿", "Food & drink", 0),
            RoomStatusItem("cafe", "Café", "☕", "Food & drink", 1),
        )

        composeRule.setContent {
            BbcRadio2Theme {
                StatusManagerSheetContent(
                    allStatuses = catalog,
                    roomStatusesSynced = true,
                    canEdit = true,
                    onAddStatus = { label, emoji, group -> added = Triple(label, emoji, group) },
                    onUpdateStatus = { id, label, _, _ -> updated = id to label },
                    onRemoveStatus = { removedId = it },
                    onRestoreStatus = {},
                    onClose = {},
                )
            }
        }

        // Add new status.
        composeRule.onNodeWithTag("status_manager_new_label").performTextInput("Late night tea")
        composeRule.onNodeWithTag("status_manager_add_button").performClick()
        assertEquals("Late night tea", added?.first)
        assertEquals("✨", added?.second)
        assertEquals("Custom", added?.third)

        // Filter down to Snacking, edit its label, and save.
        composeRule.onNodeWithTag("status_manager_list").performScrollToKey("filter_bar")
        composeRule.onNodeWithTag("status_manager_filter_input").performTextInput("Snack")
        composeRule.onNodeWithTag("status_manager_list").performScrollToKey("snacking")
        composeRule.onNodeWithTag("edit_status_snacking").performClick()
        composeRule.onNodeWithTag("status_manager_list").performScrollToKey("snacking")
        composeRule.onNodeWithTag("status_edit_label").performTextClearance()
        composeRule.onNodeWithTag("status_edit_label").performTextInput("Crunch time")
        composeRule.onNodeWithTag("save_status_snacking").performClick()
        assertEquals("snacking" to "Crunch time", updated)

        // Soft-remove status.
        composeRule.onNodeWithTag("status_manager_list").performScrollToKey("snacking")
        composeRule.onNodeWithTag("remove_status_snacking").performClick()
        assertEquals("snacking", removedId)
    }
}
