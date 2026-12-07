package com.pocketforge.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_sessions ORDER BY updatedAt DESC")
    fun observeSessions(): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: String): ChatSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: ChatSessionEntity)

    @Query("DELETE FROM chat_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAt ASC")
    fun observeMessages(sessionId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAt ASC")
    suspend fun getMessagesOnce(sessionId: String): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: ChatMessageEntity)

    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun clearSessionMessages(sessionId: String)
}

@Dao
interface PromptSkillDao {
    @Query("SELECT * FROM prompt_skills ORDER BY updatedAt DESC")
    fun observeSkills(): Flow<List<PromptSkillEntity>>

    @Query("SELECT COUNT(*) FROM prompt_skills")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSkill(skill: PromptSkillEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSkills(skills: List<PromptSkillEntity>)

    @Query("DELETE FROM prompt_skills WHERE id = :id")
    suspend fun deleteSkill(id: String)
}

@Dao
interface ModelProfileDao {
    @Query("SELECT * FROM model_profiles ORDER BY id ASC")
    fun observeProfiles(): Flow<List<ModelProfileEntity>>

    @Query("SELECT * FROM model_profiles WHERE id = :id LIMIT 1")
    suspend fun getProfileById(id: String): ModelProfileEntity?

    @Query("SELECT COUNT(*) FROM model_profiles")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: ModelProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfiles(profiles: List<ModelProfileEntity>)

    @Query("DELETE FROM model_profiles WHERE id = :id")
    suspend fun deleteProfile(id: String)
}

@Dao
interface UsageDao {
    @Query("SELECT * FROM usage_records WHERE yearMonth = :yearMonth ORDER BY recordedAt DESC")
    fun observeUsageForMonth(yearMonth: String): Flow<List<UsageRecordEntity>>

    @Query("SELECT * FROM usage_records WHERE yearMonth = :yearMonth")
    suspend fun getUsageForMonthOnce(yearMonth: String): List<UsageRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsage(record: UsageRecordEntity)

    @Query("DELETE FROM usage_records WHERE yearMonth = :yearMonth")
    suspend fun clearUsageForMonth(yearMonth: String)
}
