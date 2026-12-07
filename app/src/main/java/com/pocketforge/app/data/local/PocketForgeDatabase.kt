package com.pocketforge.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        ChatSessionEntity::class,
        ChatMessageEntity::class,
        PromptSkillEntity::class,
        ModelProfileEntity::class,
        UsageRecordEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(PocketForgeTypeConverters::class)
abstract class PocketForgeDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun promptSkillDao(): PromptSkillDao
    abstract fun modelProfileDao(): ModelProfileDao
    abstract fun usageDao(): UsageDao

    companion object {
        fun build(context: Context): PocketForgeDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                PocketForgeDatabase::class.java,
                "pocketforge_workspace.db"
            ).build()
        }
    }
}
