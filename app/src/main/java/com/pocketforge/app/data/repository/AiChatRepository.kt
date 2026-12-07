package com.pocketforge.app.data.repository

import com.pocketforge.app.data.local.ChatDao
import com.pocketforge.app.data.local.ChatMessageEntity
import com.pocketforge.app.data.local.ChatSessionEntity
import com.pocketforge.app.data.local.DefaultSeeds
import com.pocketforge.app.data.local.WorkspacePreferencesDataStore
import com.pocketforge.app.data.remote.ai.AiStreamingClient
import com.pocketforge.app.domain.model.ChatMessage
import com.pocketforge.app.domain.model.ChatRole
import com.pocketforge.app.domain.model.ChatSession
import com.pocketforge.app.domain.model.ModelProfile
import com.pocketforge.app.domain.model.PromptSkill
import com.pocketforge.app.domain.model.StreamEvent
import com.pocketforge.app.domain.model.TemplateContextVariables
import com.pocketforge.app.domain.parser.PromptTemplateRenderer
import com.pocketforge.app.domain.parser.TokenEstimator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

class AiChatRepository(
    private val chatDao: ChatDao,
    private val vaultRepository: VaultRepository,
    private val promptSkillRepository: PromptSkillRepository,
    private val preferencesDataStore: WorkspacePreferencesDataStore,
    private val aiStreamingClient: AiStreamingClient
) {
    val sessions: Flow<List<ChatSession>> = chatDao.observeSessions().map { list ->
        list.map { it.toDomain() }
    }

    val activeSessionId: Flow<String?> = preferencesDataStore.activeSessionId

    private val sessionInitMutex = Mutex()

    private val _streamingMessage = MutableStateFlow<ChatMessage?>(null)
    val streamingMessage: StateFlow<ChatMessage?> = _streamingMessage.asStateFlow()

    fun observeMessages(sessionId: String): Flow<List<ChatMessage>> =
        chatDao.observeMessages(sessionId).map { list -> list.map { it.toDomain() } }

    suspend fun ensureDefaultSession(): ChatSession = sessionInitMutex.withLock {
        val currentId = preferencesDataStore.activeSessionId.first()
        if (!currentId.isNullOrBlank()) {
            chatDao.getSessionById(currentId)?.let { return@withLock it.toDomain() }
        }
        val existing = chatDao.observeSessions().first().firstOrNull()
        if (existing != null) {
            preferencesDataStore.setActiveSessionId(existing.id)
            return@withLock existing.toDomain()
        }
        return@withLock createSession("Main Coding Session")
    }

    suspend fun createSession(
        title: String = "Session ${System.currentTimeMillis() % 1000}",
        profileId: String = DefaultSeeds.starterProfiles.first().id
    ): ChatSession {
        val skills = promptSkillRepository.skills.first()
        val autoSkillIds = skills.filter { it.isAutoInjected }.map { it.id }
        val session = ChatSession(
            id = UUID.randomUUID().toString(),
            title = title,
            activeProfileId = profileId,
            linkedRepoFullName = null,
            linkedBranch = null,
            activeSkillIds = autoSkillIds,
            updatedAt = System.currentTimeMillis()
        )
        chatDao.upsertSession(ChatSessionEntity.fromDomain(session))
        preferencesDataStore.setActiveSessionId(session.id)
        return session
    }

    suspend fun selectSession(sessionId: String) {
        preferencesDataStore.setActiveSessionId(sessionId)
    }

    suspend fun deleteSession(sessionId: String) {
        chatDao.deleteSession(sessionId)
        val remaining = chatDao.observeSessions().first().firstOrNull()
        if (remaining != null) {
            preferencesDataStore.setActiveSessionId(remaining.id)
        } else {
            createSession("Main Coding Session")
        }
    }

    suspend fun updateSessionProfile(sessionId: String, profileId: String) {
        val entity = chatDao.getSessionById(sessionId) ?: return
        chatDao.upsertSession(
            entity.copy(
                activeProfileId = profileId,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun toggleSkillForSession(sessionId: String, skillId: String) {
        val entity = chatDao.getSessionById(sessionId) ?: return
        val updatedSkills = if (skillId in entity.activeSkillIds) {
            entity.activeSkillIds - skillId
        } else {
            entity.activeSkillIds + skillId
        }
        chatDao.upsertSession(
            entity.copy(
                activeSkillIds = updatedSkills,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearSessionHistory(sessionId: String) {
        chatDao.clearSessionMessages(sessionId)
    }

    suspend fun sendUserMessageAndStream(
        session: ChatSession,
        userText: String,
        profile: ModelProfile,
        allSkills: List<PromptSkill>,
        contextVariables: TemplateContextVariables
    ): Result<ChatMessage> {
        vaultRepository.awaitReady()
        val settings = vaultRepository.budgetSettings.first()
        val budgetStatus = vaultRepository.getBudgetStatusSnapshot(settings)
        if (budgetStatus.isBlocked) {
            return Result.failure(IllegalStateException(budgetStatus.warningMessage ?: "Monthly budget limit reached."))
        }

        val apiKey = vaultRepository.getApiKey(profile.provider)
        if (apiKey.isBlank()) {
            return Result.failure(
                IllegalStateException("No API key saved for ${profile.provider.displayName}. Open the Vault tab to add one.")
            )
        }

        val now = System.currentTimeMillis()
        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            sessionId = session.id,
            role = ChatRole.USER,
            content = userText.trim(),
            createdAt = now
        )
        chatDao.upsertMessage(ChatMessageEntity.fromDomain(userMsg))

        val autoTitle = if (session.title.startsWith("Main ") || session.title.startsWith("Session ")) {
            userText.trim().lineSequence().firstOrNull()?.take(36)?.ifBlank { session.title } ?: session.title
        } else session.title

        chatDao.upsertSession(
            ChatSessionEntity.fromDomain(
                session.copy(title = autoTitle, updatedAt = now)
            )
        )

        val history = chatDao.getMessagesOnce(session.id).map { it.toDomain() }
        val activeSkills = allSkills.filter { it.id in session.activeSkillIds || it.isAutoInjected }
        val systemPrompt = PromptTemplateRenderer.buildSystemPrompt(activeSkills, contextVariables)
        val customBaseUrl = vaultRepository.getCustomBaseUrl(profile.provider)

        val assistantId = UUID.randomUUID().toString()
        val contentBuilder = StringBuilder()
        val reasoningBuilder = StringBuilder()
        var reportedInputTokens = 0
        var reportedOutputTokens = 0
        var hasReportedUsage = false
        var streamErrorMessage: String? = null

        val initialDraft = ChatMessage(
            id = assistantId,
            sessionId = session.id,
            role = ChatRole.ASSISTANT,
            content = "",
            reasoningContent = null,
            provider = profile.provider,
            modelId = profile.modelId,
            isStreaming = true,
            createdAt = System.currentTimeMillis()
        )
        _streamingMessage.value = initialDraft

        var wasCancelled = false
        var lastUiEmitMs = 0L
        try {
            aiStreamingClient.streamCompletion(
                profile = profile,
                apiKey = apiKey,
                customBaseUrl = customBaseUrl,
                systemPrompt = systemPrompt,
                history = history
            ).collect { event ->
                when (event) {
                    is StreamEvent.DeltaText -> {
                        contentBuilder.append(event.text)
                        val nowMs = android.os.SystemClock.uptimeMillis()
                        if (nowMs - lastUiEmitMs >= 50L) {
                            lastUiEmitMs = nowMs
                            _streamingMessage.value = _streamingMessage.value?.copy(
                                content = contentBuilder.toString()
                            )
                        }
                    }
                    is StreamEvent.DeltaReasoning -> {
                        reasoningBuilder.append(event.text)
                        val nowMs = android.os.SystemClock.uptimeMillis()
                        if (nowMs - lastUiEmitMs >= 50L) {
                            lastUiEmitMs = nowMs
                            _streamingMessage.value = _streamingMessage.value?.copy(
                                reasoningContent = reasoningBuilder.toString()
                            )
                        }
                    }
                    is StreamEvent.UsageReported -> {
                        reportedInputTokens = event.inputTokens
                        reportedOutputTokens = event.outputTokens
                        hasReportedUsage = !event.isEstimated
                    }
                    is StreamEvent.Failure -> {
                        streamErrorMessage = event.message
                    }
                    is StreamEvent.Completed -> {
                        _streamingMessage.value = _streamingMessage.value?.copy(
                            content = contentBuilder.toString(),
                            reasoningContent = reasoningBuilder.toString().takeIf { it.isNotBlank() }
                        )
                    }
                }
            }
        } catch (ce: CancellationException) {
            wasCancelled = true
            if (contentBuilder.isNotEmpty()) {
                withContext(NonCancellable) {
                    val partial = contentBuilder.toString()
                    val estIn = TokenEstimator.estimateTokens(systemPrompt) +
                        history.sumOf { TokenEstimator.estimateTokens(it.content) }
                    val estOut = TokenEstimator.estimateTokens(partial) +
                        TokenEstimator.estimateTokens(reasoningBuilder.toString())
                    val cost = TokenEstimator.computeCostUsd(profile, estIn, estOut)
                    vaultRepository.recordUsage(profile, estIn, estOut, cost, isEstimated = true)
                    chatDao.upsertMessage(
                        ChatMessageEntity.fromDomain(
                            ChatMessage(
                                id = assistantId,
                                sessionId = session.id,
                                role = ChatRole.ASSISTANT,
                                content = "$partial\n\n_(Stream stopped by user)_",
                                reasoningContent = reasoningBuilder.toString().takeIf { it.isNotBlank() },
                                provider = profile.provider,
                                modelId = profile.modelId,
                                inputTokens = estIn,
                                outputTokens = estOut,
                                costUsd = cost,
                                isUsageEstimated = true,
                                isStreaming = false,
                                isError = false,
                                createdAt = System.currentTimeMillis()
                            )
                        )
                    )
                }
            }
            throw ce
        } finally {
            _streamingMessage.value = null
        }
        if (wasCancelled) {
            return Result.failure(CancellationException("Cancelled"))
        }

        val finalContent = contentBuilder.toString()
        val finalReasoning = reasoningBuilder.toString().takeIf { it.isNotBlank() }

        val finalInputTokens = if (hasReportedUsage && reportedInputTokens > 0) {
            reportedInputTokens
        } else {
            TokenEstimator.estimateTokens(systemPrompt) +
                history.sumOf { TokenEstimator.estimateTokens(it.content) }
        }
        val finalOutputTokens = if (hasReportedUsage && reportedOutputTokens > 0) {
            reportedOutputTokens
        } else {
            TokenEstimator.estimateTokens(finalContent) +
                TokenEstimator.estimateTokens(finalReasoning.orEmpty())
        }
        val isEstimated = !hasReportedUsage
        val costUsd = TokenEstimator.computeCostUsd(profile, finalInputTokens, finalOutputTokens)

        val finalMessage = if (streamErrorMessage != null && finalContent.isBlank()) {
            ChatMessage(
                id = assistantId,
                sessionId = session.id,
                role = ChatRole.ASSISTANT,
                content = "Stream Error: $streamErrorMessage",
                reasoningContent = finalReasoning,
                provider = profile.provider,
                modelId = profile.modelId,
                inputTokens = 0,
                outputTokens = 0,
                costUsd = 0.0,
                isUsageEstimated = false,
                isStreaming = false,
                isError = true,
                createdAt = System.currentTimeMillis()
            )
        } else {
            val contentWithOptionalWarning = if (streamErrorMessage != null) {
                "$finalContent\n\n> Stream interrupted: $streamErrorMessage"
            } else {
                finalContent
            }
            if (finalInputTokens > 0 || finalOutputTokens > 0) {
                vaultRepository.recordUsage(
                    profile = profile,
                    inputTokens = finalInputTokens,
                    outputTokens = finalOutputTokens,
                    costUsd = costUsd,
                    isEstimated = isEstimated
                )
            }
            ChatMessage(
                id = assistantId,
                sessionId = session.id,
                role = ChatRole.ASSISTANT,
                content = contentWithOptionalWarning,
                reasoningContent = finalReasoning,
                provider = profile.provider,
                modelId = profile.modelId,
                inputTokens = finalInputTokens,
                outputTokens = finalOutputTokens,
                costUsd = costUsd,
                isUsageEstimated = isEstimated,
                isStreaming = false,
                isError = false,
                createdAt = System.currentTimeMillis()
            )
        }

        chatDao.upsertMessage(ChatMessageEntity.fromDomain(finalMessage))
        return if (finalMessage.isError) {
            Result.failure(IllegalStateException(finalMessage.content))
        } else {
            Result.success(finalMessage)
        }
    }
}
