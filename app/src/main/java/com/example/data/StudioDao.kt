package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface StudioDao {
    @Query("SELECT * FROM room_state WHERE id = 1")
    fun observeRoomState(): Flow<RoomStateEntity?>

    @Query("SELECT * FROM room_state WHERE id = 1")
    suspend fun getRoomState(): RoomStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveRoomState(state: RoomStateEntity)

    @Query("SELECT * FROM queue_items ORDER BY score DESC, createdAt ASC")
    fun observeQueue(): Flow<List<QueueItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQueueItem(item: QueueItemEntity): Long

    @Update
    suspend fun updateQueueItem(item: QueueItemEntity)

    @Query("DELETE FROM queue_items WHERE id = :id")
    suspend fun deleteQueueItem(id: Long)

    @Query("SELECT COUNT(*) FROM queue_items")
    suspend fun countQueueItems(): Int

    @Query("SELECT * FROM chat_messages ORDER BY createdAt ASC")
    fun observeChatMessages(): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChatMessage(msg: ChatMessageEntity)

    @Query("SELECT COUNT(*) FROM chat_messages")
    suspend fun countChatMessages(): Int

    @Query("DELETE FROM chat_messages")
    suspend fun clearChat()

    @Query("SELECT * FROM recommendations ORDER BY isDone ASC, createdAt DESC")
    fun observeRecommendations(): Flow<List<RecommendationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecommendation(item: RecommendationEntity): Long

    @Update
    suspend fun updateRecommendation(item: RecommendationEntity)

    @Query("DELETE FROM recommendations WHERE id = :id")
    suspend fun deleteRecommendation(id: Long)

    @Query("SELECT COUNT(*) FROM recommendations")
    suspend fun countRecommendations(): Int

    @Query("SELECT * FROM custom_stations ORDER BY createdAt DESC")
    fun observeCustomStations(): Flow<List<CustomStationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomStation(station: CustomStationEntity): Long

    @Query("DELETE FROM custom_stations WHERE id = :id")
    suspend fun deleteCustomStation(id: Long)

    @Query("SELECT * FROM activity_sessions ORDER BY startedAt DESC")
    fun observeActivitySessions(): Flow<List<ActivitySessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActivitySession(session: ActivitySessionEntity): Long

    @Update
    suspend fun updateActivitySession(session: ActivitySessionEntity)

    @Query("SELECT * FROM activity_sessions WHERE userId = :userId AND endedAt IS NULL LIMIT 1")
    suspend fun getActiveSession(userId: String): ActivitySessionEntity?

    @Query("SELECT COUNT(*) FROM activity_sessions")
    suspend fun countActivitySessions(): Int

    @Query("DELETE FROM rumble_matches")
    suspend fun clearRumbleMatches()

    @Query("DELETE FROM queue_items")
    suspend fun clearQueue()

    @Query("DELETE FROM recommendations")
    suspend fun clearRecommendations()

    @Query("DELETE FROM custom_stations")
    suspend fun clearCustomStations()

    @Query("DELETE FROM activity_sessions")
    suspend fun clearActivitySessions()

    @Query("SELECT * FROM room_statuses ORDER BY sortOrder ASC, label ASC")
    fun observeRoomStatuses(): Flow<List<RoomStatusEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoomStatus(status: RoomStatusEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoomStatuses(statuses: List<RoomStatusEntity>)

    @Query("DELETE FROM room_statuses")
    suspend fun clearRoomStatuses()

    @Query("SELECT * FROM rumble_matches ORDER BY createdAt DESC LIMIT 30")
    fun observeRumbleMatches(): Flow<List<RumbleMatchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRumbleMatch(match: RumbleMatchEntity)
}
