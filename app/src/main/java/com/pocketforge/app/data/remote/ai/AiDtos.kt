package com.pocketforge.app.data.remote.ai

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// --- OpenAI / DeepSeek / OpenRouter DTOs ---

@Serializable
data class OpenAiMessageDto(
    val role: String,
    val content: String
)

@Serializable
data class OpenAiStreamOptionsDto(
    @SerialName("include_usage") val includeUsage: Boolean = true
)

@Serializable
data class OpenAiChatRequestDto(
    val model: String,
    val messages: List<OpenAiMessageDto>,
    val stream: Boolean = true,
    @SerialName("stream_options") val streamOptions: OpenAiStreamOptionsDto? = OpenAiStreamOptionsDto(true),
    val temperature: Double? = null,
    @SerialName("max_tokens") val maxTokens: Int? = null,
    @SerialName("max_completion_tokens") val maxCompletionTokens: Int? = null
)

@Serializable
data class OpenAiStreamDeltaDto(
    val content: String? = null,
    @SerialName("reasoning_content") val reasoningContent: String? = null,
    val reasoning: String? = null
)

@Serializable
data class OpenAiStreamChoiceDto(
    val index: Int = 0,
    val delta: OpenAiStreamDeltaDto? = null,
    @SerialName("finish_reason") val finishReason: String? = null
)

@Serializable
data class OpenAiUsageDto(
    @SerialName("prompt_tokens") val promptTokens: Int = 0,
    @SerialName("completion_tokens") val completionTokens: Int = 0,
    @SerialName("total_tokens") val totalTokens: Int = 0
)

@Serializable
data class OpenAiErrorBodyDto(
    val message: String? = null,
    val type: String? = null,
    val code: String? = null
)

@Serializable
data class OpenAiStreamChunkDto(
    val choices: List<OpenAiStreamChoiceDto> = emptyList(),
    val usage: OpenAiUsageDto? = null,
    val error: OpenAiErrorBodyDto? = null
)

// --- Anthropic Messages DTOs ---

@Serializable
data class AnthropicThinkingDto(
    val type: String = "enabled",
    @SerialName("budget_tokens") val budgetTokens: Int
)

@Serializable
data class AnthropicMessageDto(
    val role: String,
    val content: String
)

@Serializable
data class AnthropicMessagesRequestDto(
    val model: String,
    @SerialName("max_tokens") val maxTokens: Int,
    val system: String? = null,
    val messages: List<AnthropicMessageDto>,
    val stream: Boolean = true,
    val temperature: Double? = null,
    val thinking: AnthropicThinkingDto? = null
)

@Serializable
data class AnthropicUsageDto(
    @SerialName("input_tokens") val inputTokens: Int? = null,
    @SerialName("output_tokens") val outputTokens: Int? = null
)

@Serializable
data class AnthropicDeltaDto(
    val type: String? = null,
    val text: String? = null,
    val thinking: String? = null,
    @SerialName("stop_reason") val stopReason: String? = null
)

@Serializable
data class AnthropicMessageEnvelopeDto(
    val usage: AnthropicUsageDto? = null
)

@Serializable
data class AnthropicStreamEventDto(
    val type: String? = null,
    val delta: AnthropicDeltaDto? = null,
    val message: AnthropicMessageEnvelopeDto? = null,
    val usage: AnthropicUsageDto? = null,
    val error: OpenAiErrorBodyDto? = null
)
