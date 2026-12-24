package com.example

import com.example.data.RemoteProfile
import com.example.data.RoomStateEntity
import com.example.data.RoomUser
import com.example.data.StudioRepository
import com.example.ui.StudioUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UserAccessControlTest {

    private fun profile(id: String, name: String) = RemoteProfile(
        id = id,
        displayName = name,
        waterGlasses = 0,
        waterOn = null,
        ateOn = null,
        dinnerOn = null,
        bedTime = null,
        wakeTime = null,
    )

    @Test
    fun mapProfiles_kikishiBeforeRafael_noCollision() {
        val profiles = listOf(
            profile("uuid-k", "kikishi"),
            profile("uuid-r", "rafael967"),
        )
        val mapped = StudioRepository.mapProfilesToRoomUsers(profiles)
        assertEquals(RoomUser.TEXAS, mapped["uuid-k"])
        assertEquals(RoomUser.RAFAEL, mapped["uuid-r"])
    }

    @Test
    fun mapProfiles_rafaelBeforeKikishi_mapsCorrectly() {
        val profiles = listOf(
            profile("uuid-r", "Rafael"),
            profile("uuid-k", "Kikishi"),
        )
        val mapped = StudioRepository.mapProfilesToRoomUsers(profiles)
        assertEquals(RoomUser.RAFAEL, mapped["uuid-r"])
        assertEquals(RoomUser.TEXAS, mapped["uuid-k"])
    }

    @Test
    fun mapProfiles_unknownFirstBeforeRafael_assignsDistinctSlots() {
        val profiles = listOf(
            profile("uuid-1", "Andre"),
            profile("uuid-2", "rafael967"),
        )
        val mapped = StudioRepository.mapProfilesToRoomUsers(profiles)
        assertEquals(RoomUser.RAFAEL, mapped["uuid-2"])
        assertEquals(RoomUser.TEXAS, mapped["uuid-1"])
    }

    @Test
    fun resolveIdentity_doesNotGuessUnknownUser() {
        assertEquals(RoomUser.RAFAEL, StudioRepository.resolveRoomUserFromIdentity("Rafael Silva", "r@example.com"))
        assertEquals(RoomUser.TEXAS, StudioRepository.resolveRoomUserFromIdentity("kikishi", "k@example.com"))
        assertEquals(RoomUser.TEXAS, StudioRepository.resolveRoomUserFromIdentity("texas", "t@example.com"))
        assertNull(StudioRepository.resolveRoomUserFromIdentity("Other User", "other@example.com"))
    }

    @Test
    fun uiState_kikishiCannotModifyRafaelOrUnknownItems() {
        val state = StudioUiState(
            roomState = RoomStateEntity(
                activeUserId = RoomUser.TEXAS.id,
                rafaelDisplayName = "rafael967",
                texasDisplayName = "kikishi",
                rafaelStatusesCsv = "caffeinated",
                texasStatusesCsv = "hydrated",
            ),
            activeUserIdVerified = RoomUser.TEXAS.id,
        )

        assertTrue(state.isOwnUser(RoomUser.TEXAS))
        assertFalse(state.isOwnUser(RoomUser.RAFAEL))

        assertTrue(state.isOwnItem(RoomUser.TEXAS.id))
        assertFalse(state.isOwnItem(RoomUser.RAFAEL.id))
        assertFalse(state.isOwnItem(""))

        assertEquals("kikishi", state.displayNameOf(RoomUser.TEXAS))
        assertEquals("rafael967", state.displayNameOf(RoomUser.RAFAEL))
        assertEquals("Room member", state.displayNameOfId(""))

        assertEquals(setOf("hydrated"), state.statusesFor(RoomUser.TEXAS))
        assertEquals(setOf("caffeinated"), state.statusesFor(RoomUser.RAFAEL))
        assertEquals(setOf("hydrated"), state.activeStatusKeys)
    }

    @Test
    fun uiState_rafaelCannotModifyKikishi() {
        val state = StudioUiState(
            roomState = RoomStateEntity(activeUserId = RoomUser.RAFAEL.id),
            activeUserIdVerified = RoomUser.RAFAEL.id,
        )

        assertTrue(state.isOwnUser(RoomUser.RAFAEL))
        assertFalse(state.isOwnUser(RoomUser.TEXAS))
        assertTrue(state.isOwnItem(RoomUser.RAFAEL.id))
        assertFalse(state.isOwnItem(RoomUser.TEXAS.id))
        assertFalse(state.isOwnItem(""))
    }

    @Test
    fun uiState_unverifiedUserCannotModifyAnyone() {
        val state = StudioUiState(
            roomState = RoomStateEntity(activeUserId = RoomUser.RAFAEL.id),
            activeUserIdVerified = null,
        )

        assertFalse(state.isIdentityVerified)
        assertFalse(state.isOwnUser(RoomUser.RAFAEL))
        assertFalse(state.isOwnUser(RoomUser.TEXAS))
        assertFalse(state.isOwnItem(RoomUser.RAFAEL.id))
        assertFalse(state.isOwnItem(RoomUser.TEXAS.id))
    }
}
