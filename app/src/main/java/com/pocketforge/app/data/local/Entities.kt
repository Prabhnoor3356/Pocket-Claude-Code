package com.pocketforge.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.pocketforge.app.domain.model.AiProvider
import com.pocketforge.app.domain.model.ChatMessage
import com.pocketforge.app.domain.model.ChatRole
import com.pocketforge.app.domain.model.ChatSession
import com.pocketforge.app.domain.model.ModelProfile
import com.pocketforge.app.domain.model.PromptSkill
import com.pocketforge.app.domain.model.SkillCategory
import com.pocketforge.app.domain.model.TaskProfileKind
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class PocketForgeTypeConverters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromStringList(list: List<String>): String = json.encodeToString(list)

    @TypeConverter
    fun toStringList(raw: String): List<String> =
        if (raw.isBlank()) emptyList() else runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
}

@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val activeProfileId: String,
    val linkedRepoFullName: String?,
    val linkedBranch: String?,
    val activeSkillIds: List<String>,
    val updatedAt: Long
) {
    fun toDomain() = ChatSession(
        id = id,
        title = title,
        activeProfileId = activeProfileId,
        linkedRepoFullName = linkedRepoFullName,
        linkedBranch = linkedBranch,
        activeSkillIds = activeSkillIds,
        updatedAt = updatedAt
    )

    companion object {
        fun fromDomain(session: ChatSession) = ChatSessionEntity(
            id = session.id,
            title = session.title,
            activeProfileId = session.activeProfileId,
            linkedRepoFullName = session.linkedRepoFullName,
            linkedBranch = session.linkedBranch,
            activeSkillIds = session.activeSkillIds,
            updatedAt = session.updatedAt
        )
    }
}

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val role: String,
    val content: String,
    val reasoningContent: String?,
    val providerId: String?,
    val modelId: String?,
    val inputTokens: Int,
    val outputTokens: Int,
    val costUsd: Double,
    val isUsageEstimated: Boolean,
    val isError: Boolean,
    val createdAt: Long
) {
    fun toDomain() = ChatMessage(
        id = id,
        sessionId = sessionId,
        role = ChatRole.entries.firstOrNull { it.name == role } ?: ChatRole.USER,
        content = content,
        reasoningContent = reasoningContent,
        provider = providerId?.let { AiProvider.fromId(it) },
        modelId = modelId,
        inputTokens = inputTokens,
        outputTokens = outputTokens,
        costUsd = costUsd,
        isUsageEstimated = isUsageEstimated,
        isStreaming = false,
        isError = isError,
        createdAt = createdAt
    )

    companion object {
        fun fromDomain(msg: ChatMessage) = ChatMessageEntity(
            id = msg.id,
            sessionId = msg.sessionId,
            role = msg.role.name,
            content = msg.content,
            reasoningContent = msg.reasoningContent,
            providerId = msg.provider?.id,
            modelId = msg.modelId,
            inputTokens = msg.inputTokens,
            outputTokens = msg.outputTokens,
            costUsd = msg.costUsd,
            isUsageEstimated = msg.isUsageEstimated,
            isError = msg.isError,
            createdAt = msg.createdAt
        )
    }
}

@Entity(tableName = "prompt_skills")
data class PromptSkillEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String,
    val tags: List<String>,
    val content: String,
    val isAutoInjected: Boolean,
    val updatedAt: Long
) {
    fun toDomain() = PromptSkill(
        id = id,
        title = title,
        category = SkillCategory.fromName(category),
        tags = tags,
        content = content,
        isAutoInjected = isAutoInjected,
        updatedAt = updatedAt
    )

    companion object {
        fun fromDomain(skill: PromptSkill) = PromptSkillEntity(
            id = skill.id,
            title = skill.title,
            category = skill.category.name,
            tags = skill.tags,
            content = skill.content,
            isAutoInjected = skill.isAutoInjected,
            updatedAt = skill.updatedAt
        )
    }
}

@Entity(tableName = "model_profiles")
data class ModelProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: String,
    val providerId: String,
    val modelId: String,
    val tagline: String,
    val maxTokens: Int,
    val temperature: Double,
    val inputCostPerMillionUsd: Double,
    val outputCostPerMillionUsd: Double,
    val thinkingBudgetTokens: Int?
) {
    fun toDomain() = ModelProfile(
        id = id,
        name = name,
        kind = TaskProfileKind.entries.firstOrNull { it.name == kind } ?: TaskProfileKind.CUSTOM,
        provider = AiProvider.fromId(providerId),
        modelId = modelId,
        tagline = tagline,
        maxTokens = maxTokens,
        temperature = temperature,
        inputCostPerMillionUsd = inputCostPerMillionUsd,
        outputCostPerMillionUsd = outputCostPerMillionUsd,
        thinkingBudgetTokens = thinkingBudgetTokens
    )

    companion object {
        fun fromDomain(profile: ModelProfile) = ModelProfileEntity(
            id = profile.id,
            name = profile.name,
            kind = profile.kind.name,
            providerId = profile.provider.id,
            modelId = profile.modelId,
            tagline = profile.tagline,
            maxTokens = profile.maxTokens,
            temperature = profile.temperature,
            inputCostPerMillionUsd = profile.inputCostPerMillionUsd,
            outputCostPerMillionUsd = profile.outputCostPerMillionUsd,
            thinkingBudgetTokens = profile.thinkingBudgetTokens
        )
    }
}

@Entity(
    tableName = "usage_records",
    indices = [Index("yearMonth")]
)
data class UsageRecordEntity(
    @PrimaryKey val id: String,
    val yearMonth: String,
    val providerId: String,
    val modelId: String,
    val profileId: String,
    val inputTokens: Int,
    val outputTokens: Int,
    val costUsd: Double,
    val isEstimated: Boolean,
    val recordedAt: Long
)
