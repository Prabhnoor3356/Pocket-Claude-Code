package com.pocketforge.app.data.remote.ai

import com.pocketforge.app.domain.model.AiProvider
import com.pocketforge.app.domain.model.ChatMessage
import com.pocketforge.app.domain.model.ChatRole
import com.pocketforge.app.domain.model.ModelProfile
import com.pocketforge.app.domain.model.ProviderWireFormat
import com.pocketforge.app.domain.model.StreamEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class AiStreamingClient(
    baseClient: OkHttpClient = OkHttpClient()
) {
    private val sseClient: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS) // Required for long-lived SSE streams
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val shortClient: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        explicitNulls = false
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun streamCompletion(
        profile: ModelProfile,
        apiKey: String,
        customBaseUrl: String?,
        systemPrompt: String,
        history: List<ChatMessage>
    ): Flow<StreamEvent> = callbackFlow {
        if (apiKey.isBlank()) {
            trySend(
                StreamEvent.Failure(
                    "Missing API key for ${profile.provider.displayName}. Configure it in the Vault tab."
                )
            )
            close()
            return@callbackFlow
        }

        val endpoint = AiUrlHelper.resolveChatEndpoint(profile.provider, customBaseUrl)
        val request = buildStreamingRequest(
            endpoint = endpoint,
            profile = profile,
            apiKey = apiKey,
            systemPrompt = systemPrompt,
            history = history
        )

        val completedSignaled = AtomicBoolean(false)
        val anthropicInputTokens = AtomicInteger(0)
        val anthropicOutputTokens = AtomicInteger(0)

        val listener = object : EventSourceListener() {
            override fun onEvent(
                eventSource: EventSource,
                id: String?,
                type: String?,
                data: String
            ) {
                val trimmed = data.trim()
                if (trimmed.isEmpty()) return

                if (profile.provider.wireFormat == ProviderWireFormat.OPENAI_CHAT_COMPLETIONS) {
                    if (trimmed == "[DONE]") {
                        if (completedSignaled.compareAndSet(false, true)) {
                            trySend(StreamEvent.Completed("stop"))
                        }
                        close()
                        return
                    }
                    handleOpenAiEvent(trimmed) { event ->
                        trySend(event)
                        if (event is StreamEvent.Failure) {
                            completedSignaled.set(true)
                            close()
                        }
                    }
                } else {
                    handleAnthropicEvent(
                        eventType = type,
                        data = trimmed,
                        inputTokensCounter = anthropicInputTokens,
                        outputTokensCounter = anthropicOutputTokens
                    ) { event ->
                        trySend(event)
                        if (event is StreamEvent.Completed || event is StreamEvent.Failure) {
                            completedSignaled.set(true)
                            close()
                        }
                    }
                }
            }

            override fun onClosed(eventSource: EventSource) {
                if (completedSignaled.compareAndSet(false, true)) {
                    trySend(StreamEvent.Completed(null))
                }
                close()
            }

            override fun onFailure(
                eventSource: EventSource,
                t: Throwable?,
                response: Response?
            ) {
                if (completedSignaled.get()) {
                    close()
                    return
                }
                val code = response?.code
                val rawErr = runCatching { response?.body?.string() }.getOrNull()
                val readableError = extractReadableError(code, rawErr, t)
                completedSignaled.set(true)
                trySend(StreamEvent.Failure(readableError, code))
                close()
            }
        }

        val eventSource = EventSources.createFactory(sseClient).newEventSource(request, listener)
        awaitClose {
            eventSource.cancel()
        }
    }

    suspend fun verifyConnection(
        provider: AiProvider,
        apiKey: String,
        customBaseUrl: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("API key is empty."))
        }
        val modelsUrl = AiUrlHelper.resolveModelsEndpoint(provider, customBaseUrl)
        val reqBuilder = Request.Builder()
            .url(modelsUrl)
            .get()
            .header("Accept", "application/json")

        if (provider == AiProvider.ANTHROPIC) {
            reqBuilder
                .header("x-api-key", apiKey)
                .header("anthropic-version", ANTHROPIC_VERSION)
        } else {
            reqBuilder.header("Authorization", "Bearer $apiKey")
            if (provider == AiProvider.OPENROUTER) {
                reqBuilder
                    .header("HTTP-Referer", "https://github.com/Prabhnoor3356/Pocket-Claude-Code")
                    .header("X-Title", "Pocket Claude Android")
            }
        }

        runCatching {
            shortClient.newCall(reqBuilder.build()).execute().use { response ->
                if (response.isSuccessful) {
                    "Connected (${response.code}) to ${provider.displayName}"
                } else {
                    val body = response.body?.string().orEmpty()
                    throw IllegalStateException(extractReadableError(response.code, body, null))
                }
            }
        }
    }

    private fun buildStreamingRequest(
        endpoint: String,
        profile: ModelProfile,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatMessage>
    ): Request {
        val cleanedHistory = history
            .filter { !it.isError && it.content.isNotBlank() && it.role != ChatRole.SYSTEM }

        val builder = Request.Builder()
            .url(endpoint)
            .header("Accept", "text/event-stream")
            .header("Cache-Control", "no-cache")

        val bodyJson = when (profile.provider.wireFormat) {
            ProviderWireFormat.ANTHROPIC_MESSAGES -> {
                builder
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", ANTHROPIC_VERSION)

                val thinkingBudget = profile.thinkingBudgetTokens?.takeIf { it > 0 }
                val effectiveMaxTokens = if (thinkingBudget != null) {
                    maxOf(profile.maxTokens, thinkingBudget + 1024)
                } else {
                    profile.maxTokens
                }
                val dto = AnthropicMessagesRequestDto(
                    model = profile.modelId,
                    maxTokens = effectiveMaxTokens,
                    system = systemPrompt.takeIf { it.isNotBlank() },
                    messages = cleanedHistory.map { msg ->
                        AnthropicMessageDto(
                            role = if (msg.role == ChatRole.USER) "user" else "assistant",
                            content = msg.content
                        )
                    },
                    stream = true,
                    temperature = if (thinkingBudget != null) 1.0 else profile.temperature,
                    thinking = thinkingBudget?.let { AnthropicThinkingDto(budgetTokens = it) }
                )
                json.encodeToString(dto)
            }

            ProviderWireFormat.OPENAI_CHAT_COMPLETIONS -> {
                builder.header("Authorization", "Bearer $apiKey")
                if (profile.provider == AiProvider.OPENROUTER) {
                    builder
                        .header("HTTP-Referer", "https://github.com/Prabhnoor3356/Pocket-Claude-Code")
                        .header("X-Title", "Pocket Claude Android")
                }

                val isOpenAiReasoningModel = profile.provider == AiProvider.OPENAI &&
                    (profile.modelId.startsWith("o1") ||
                        profile.modelId.startsWith("o3") ||
                        profile.modelId.startsWith("o4"))

                val messages = buildList {
                    if (systemPrompt.isNotBlank()) {
                        add(OpenAiMessageDto(role = "system", content = systemPrompt))
                    }
                    cleanedHistory.forEach { msg ->
                        add(
                            OpenAiMessageDto(
                                role = if (msg.role == ChatRole.USER) "user" else "assistant",
                                content = msg.content
                            )
                        )
                    }
                }

                val dto = OpenAiChatRequestDto(
                    model = profile.modelId,
                    messages = messages,
                    stream = true,
                    streamOptions = if (profile.provider == AiProvider.OPENAI ||
                        profile.provider == AiProvider.DEEPSEEK ||
                        profile.provider == AiProvider.OPENROUTER
                    ) {
                        OpenAiStreamOptionsDto(includeUsage = true)
                    } else null,
                    temperature = if (isOpenAiReasoningModel) null else profile.temperature,
                    maxTokens = if (isOpenAiReasoningModel) null else profile.maxTokens,
                    maxCompletionTokens = if (isOpenAiReasoningModel) profile.maxTokens else null
                )
                json.encodeToString(dto)
            }
        }

        return builder
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()
    }

    private fun handleOpenAiEvent(
        data: String,
        emit: (StreamEvent) -> Unit
    ) {
        val chunk = runCatching { json.decodeFromString<OpenAiStreamChunkDto>(data) }.getOrNull() ?: return
        chunk.error?.message?.let { errMsg ->
            emit(StreamEvent.Failure(errMsg))
            return
        }
        chunk.choices.forEach { choice ->
            val delta = choice.delta
            val reasoning = delta?.reasoningContent ?: delta?.reasoning
            if (!reasoning.isNullOrEmpty()) {
                emit(StreamEvent.DeltaReasoning(reasoning))
            }
            if (!delta?.content.isNullOrEmpty()) {
                emit(StreamEvent.DeltaText(delta!!.content!!))
            }
        }
        chunk.usage?.let { usage ->
            if (usage.promptTokens > 0 || usage.completionTokens > 0) {
                emit(
                    StreamEvent.UsageReported(
                        inputTokens = usage.promptTokens,
                        outputTokens = usage.completionTokens,
                        isEstimated = false
                    )
                )
            }
        }
    }

    private fun handleAnthropicEvent(
        eventType: String?,
        data: String,
        inputTokensCounter: AtomicInteger,
        outputTokensCounter: AtomicInteger,
        emit: (StreamEvent) -> Unit
    ) {
        val evt = runCatching { json.decodeFromString<AnthropicStreamEventDto>(data) }.getOrNull() ?: return
        val resolvedType = eventType ?: evt.type

        when (resolvedType) {
            "error" -> {
                emit(StreamEvent.Failure(evt.error?.message ?: "Anthropic stream error"))
            }
            "message_start" -> {
                evt.message?.usage?.inputTokens?.let { inputTokensCounter.set(it) }
                evt.message?.usage?.outputTokens?.let { outputTokensCounter.set(it) }
            }
            "content_block_delta" -> {
                val delta = evt.delta ?: return
                if (!delta.thinking.isNullOrEmpty()) {
                    emit(StreamEvent.DeltaReasoning(delta.thinking))
                }
                if (!delta.text.isNullOrEmpty()) {
                    emit(StreamEvent.DeltaText(delta.text))
                }
            }
            "message_delta" -> {
                evt.usage?.outputTokens?.let { outputTokensCounter.set(it) }
                val inTok = inputTokensCounter.get()
                val outTok = outputTokensCounter.get()
                if (inTok > 0 || outTok > 0) {
                    emit(
                        StreamEvent.UsageReported(
                            inputTokens = inTok,
                            outputTokens = outTok,
                            isEstimated = false
                        )
                    )
                }
            }
            "message_stop" -> {
                val inTok = inputTokensCounter.get()
                val outTok = outputTokensCounter.get()
                if (inTok > 0 || outTok > 0) {
                    emit(
                        StreamEvent.UsageReported(
                            inputTokens = inTok,
                            outputTokens = outTok,
                            isEstimated = false
                        )
                    )
                }
                emit(StreamEvent.Completed(evt.delta?.stopReason))
            }
        }
    }

    private fun extractReadableError(
        code: Int?,
        rawBody: String?,
        throwable: Throwable?
    ): String {
        if (!rawBody.isNullOrBlank()) {
            val parsedOpenAi = runCatching { json.decodeFromString<OpenAiStreamChunkDto>(rawBody) }.getOrNull()
            val msg = parsedOpenAi?.error?.message
            if (!msg.isNullOrBlank()) {
                return if (code != null) "HTTP $code: $msg" else msg
            }
            val parsedAnthropic = runCatching { json.decodeFromString<AnthropicStreamEventDto>(rawBody) }.getOrNull()
            val aMsg = parsedAnthropic?.error?.message
            if (!aMsg.isNullOrBlank()) {
                return if (code != null) "HTTP $code: $aMsg" else aMsg
            }
            return "HTTP ${code ?: 0}: ${rawBody.take(240)}"
        }
        return when {
            code != null && throwable != null -> "HTTP $code: ${throwable.message ?: "Request failed"}"
            code != null -> "HTTP $code request failed"
            throwable != null -> throwable.message ?: "Network connection error"
            else -> "Streaming request failed"
        }
    }

    companion object {
        private const val ANTHROPIC_VERSION = "2023-06-01"
    }
}
