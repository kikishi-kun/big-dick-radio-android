package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "queue_items")
data class QueueItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val addedBy: String,
    val score: Int = 0,
    val myVote: Int = 0, // -1, 0, 1
    val laughCount: Int = 0,
    val angryCount: Int = 0,
    val cryCount: Int = 0,
    val playedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val totalReactions: Int get() = laughCount + angryCount + cryCount
}

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sender: String,
    val body: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "recommendations")
data class RecommendationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val addedBy: String,
    val isDone: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "custom_stations")
data class CustomStationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val streamUrl: String,
    val categoryId: String,
    val addedBy: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "activity_sessions")
data class ActivitySessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val activityId: String,
    val startedAt: Long,
    val endedAt: Long? = null,
)

@Entity(tableName = "room_statuses")
data class RoomStatusEntity(
    @PrimaryKey val id: String,
    val label: String,
    val emoji: String,
    val groupLabel: String,
    val sortOrder: Int = 0,
    val removed: Boolean = false,
) {
    fun toCatalogItem(): RoomStatusItem = RoomStatusItem(
        id = id,
        label = label,
        emoji = emoji,
        groupLabel = groupLabel,
        sortOrder = sortOrder,
        removed = removed,
    )
}

@Entity(tableName = "rumble_matches")
data class RumbleMatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val winner: String,
    val loser: String,
    val stationName: String,
    val betAmount: Int,
    val pickedFighter: String,
    val payout: Int,
    val summary: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "room_state")
data class RoomStateEntity(
    @PrimaryKey val id: Int = 1,
    val activeUserId: String = RoomUser.RAFAEL.id,
    val partyMode: Boolean = false,
    val christmasMode: Boolean = false,
    val ffxivMode: Boolean = false,
    val currentQueueId: Long? = null,
    val rafaelDrinks: Int = 0,
    val texasDrinks: Int = 0,
    val rafaelWater: Int = 2,
    val texasWater: Int = 3,
    val rafaelLunch: Boolean = false,
    val rafaelDinner: Boolean = false,
    val texasLunch: Boolean = false,
    val texasDinner: Boolean = false,
    val rafaelBed: String = "00:45",
    val rafaelWake: String = "08:30",
    val texasBed: String = "01:30",
    val texasWake: String = "09:15",
    val rafaelDisplayName: String = RoomUser.RAFAEL.displayName,
    val texasDisplayName: String = RoomUser.TEXAS.displayName,
    val buzzBucks: Int = StudioCatalog.START_BUCKS,
    val rafaelWins: Int = 0,
    val texasWins: Int = 0,
    val favoriteStationIdsCsv: String = "comercial,listen-moe,nightride,groove-salad",
    val recentStationIdsCsv: String = "",
    val rafaelStatusesCsv: String = "hydrated,caffeinated",
    val texasStatusesCsv: String = "",
    val watchTimeSeconds: Long = 0L,
)
