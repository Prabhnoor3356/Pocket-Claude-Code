package com.pocketforge.app.domain.model

enum class ProviderWireFormat {
    ANTHROPIC_MESSAGES,
    OPENAI_CHAT_COMPLETIONS
}

enum class AiProvider(
    val id: String,
    val displayName: String,
    val defaultBaseUrl: String,
    val wireFormat: ProviderWireFormat,
    val keyHint: String
) {
    ANTHROPIC(
        id = "anthropic",
        displayName = "Anthropic",
        defaultBaseUrl = "https://api.anthropic.com/",
        wireFormat = ProviderWireFormat.ANTHROPIC_MESSAGES,
        keyHint = "sk-ant-..."
    ),
    OPENAI(
        id = "openai",
        displayName = "OpenAI",
        defaultBaseUrl = "https://api.openai.com/",
        wireFormat = ProviderWireFormat.OPENAI_CHAT_COMPLETIONS,
        keyHint = "sk-proj-..."
    ),
    DEEPSEEK(
        id = "deepseek",
        displayName = "DeepSeek",
        defaultBaseUrl = "https://api.deepseek.com/",
        wireFormat = ProviderWireFormat.OPENAI_CHAT_COMPLETIONS,
        keyHint = "sk-..."
    ),
    OPENROUTER(
        id = "openrouter",
        displayName = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/",
        wireFormat = ProviderWireFormat.OPENAI_CHAT_COMPLETIONS,
        keyHint = "sk-or-v1-..."
    );

    companion object {
        fun fromId(id: String?): AiProvider =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: OPENAI
    }
}

enum class TaskProfileKind(val label: String) {
    FAST("Fast / Low-Cost"),
    REASONING("Deep Reasoning"),
    CUSTOM("Custom")
}

data class ModelProfile(
    val id: String,
    val name: String,
    val kind: TaskProfileKind,
    val provider: AiProvider,
    val modelId: String,
    val tagline: String,
    val maxTokens: Int,
    val temperature: Double,
    val inputCostPerMillionUsd: Double,
    val outputCostPerMillionUsd: Double,
    val thinkingBudgetTokens: Int? = null
)

data class ModelCatalogItem(
    val provider: AiProvider,
    val modelId: String,
    val label: String,
    val recommendedKind: TaskProfileKind,
    val inputCostPerMillionUsd: Double,
    val outputCostPerMillionUsd: Double
)

data class ProviderConfigState(
    val provider: AiProvider,
    val hasApiKey: Boolean,
    val maskedApiKey: String,
    val customBaseUrl: String,
    val effectiveBaseUrl: String,
    val isValidBaseUrl: Boolean
)

data class BudgetSettings(
    val monthlySpendLimitUsd: Double = 15.0,
    val monthlyTokenLimit: Long = 2_000_000L,
    val warningThresholdPercent: Int = 80,
    val enforceHardStop: Boolean = true
)

data class MonthlyUsageSummary(
    val yearMonth: String,
    val totalInputTokens: Long,
    val totalOutputTokens: Long,
    val totalCostUsd: Double,
    val requestCount: Int,
    val estimatedRequestCount: Int,
    val costByProviderUsd: Map<AiProvider, Double>
) {
    val totalTokens: Long
        get() = totalInputTokens + totalOutputTokens
}

enum class BudgetStatusLevel {
    NORMAL,
    WARNING,
    EXCEEDED
}

data class BudgetStatus(
    val level: BudgetStatusLevel,
    val spendRatio: Float,
    val tokenRatio: Float,
    val remainingUsd: Double,
    val remainingTokens: Long,
    val isBlocked: Boolean,
    val warningMessage: String?
)

data class ChatSession(
    val id: String,
    val title: String,
    val activeProfileId: String,
    val linkedRepoFullName: String?,
    val linkedBranch: String?,
    val activeSkillIds: List<String>,
    val updatedAt: Long
)

enum class ChatRole {
    USER,
    ASSISTANT,
    SYSTEM
}

data class ChatMessage(
    val id: String,
    val sessionId: String,
    val role: ChatRole,
    val content: String,
    val reasoningContent: String? = null,
    val provider: AiProvider? = null,
    val modelId: String? = null,
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
    val costUsd: Double = 0.0,
    val isUsageEstimated: Boolean = false,
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
    val createdAt: Long
)

sealed interface StreamEvent {
    data class DeltaText(val text: String) : StreamEvent
    data class DeltaReasoning(val text: String) : StreamEvent
    data class UsageReported(
        val inputTokens: Int,
        val outputTokens: Int,
        val isEstimated: Boolean = false
    ) : StreamEvent
    data class Completed(val stopReason: String? = null) : StreamEvent
    data class Failure(val message: String, val httpCode: Int? = null) : StreamEvent
}
