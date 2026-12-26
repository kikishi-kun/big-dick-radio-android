package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        RoomStateEntity::class,
        QueueItemEntity::class,
        ChatMessageEntity::class,
        RecommendationEntity::class,
        CustomStationEntity::class,
        ActivitySessionEntity::class,
        RoomStatusEntity::class,
        RumbleMatchEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class StudioDatabase : RoomDatabase() {
    abstract fun studioDao(): StudioDao

    companion object {
        @Volatile
        private var INSTANCE: StudioDatabase? = null

        fun getInstance(context: Context): StudioDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudioDatabase::class.java,
                    "bbc_radio_2_studio.db",
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
