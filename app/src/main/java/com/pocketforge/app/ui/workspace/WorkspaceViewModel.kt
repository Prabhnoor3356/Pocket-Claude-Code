package com.pocketforge.app.ui.workspace

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketforge.app.data.repository.AiChatRepository
import com.pocketforge.app.data.repository.GitHubRepository
import com.pocketforge.app.data.repository.PromptSkillRepository
import com.pocketforge.app.data.repository.VaultRepository
import com.pocketforge.app.data.repository.WorkspaceStagingRepository
import com.pocketforge.app.domain.model.ApplyDiffResult
import com.pocketforge.app.domain.model.BudgetStatus
import com.pocketforge.app.domain.model.ChatMessage
import com.pocketforge.app.domain.model.ChatSession
import com.pocketforge.app.domain.model.GitHubRepo
import com.pocketforge.app.domain.model.ModelProfile
import com.pocketforge.app.domain.model.ParsedCodeBlock
import com.pocketforge.app.domain.model.ParsedDiffFile
import com.pocketforge.app.domain.model.PromptSkill
import com.pocketforge.app.domain.model.ProviderConfigState
import com.pocketforge.app.domain.model.RepoFileContent
import com.pocketforge.app.domain.model.StagedFileChange
import com.pocketforge.app.domain.model.TemplateContextVariables
import com.pocketforge.app.domain.parser.DiffAndCodeParser
import com.pocketforge.app.domain.parser.PromptTemplateRenderer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WorkspaceUiState(
    val sessions: List<ChatSession> = emptyList(),
    val activeSession: ChatSession? = null,
    val messages: List<ChatMessage> = emptyList(),
    val streamingMessage: ChatMessage? = null,
    val profiles: List<ModelProfile> = emptyList(),
    val activeProfile: ModelProfile? = null,
    val allSkills: List<PromptSkill> = emptyList(),
    val providerConfigs: List<ProviderConfigState> = emptyList(),
    val budgetStatus: BudgetStatus? = null,
    val activeRepo: GitHubRepo? = null,
    val activeBranch: String? = null,
    val activeFile: RepoFileContent? = null,
    val stagedChangesCount: Int = 0,
    val isSending: Boolean = false,
    val statusBanner: String? = null
)

private data class WorkspaceCoreData(
    val sessions: List<ChatSession>,
    val activeSessionId: String?,
    val messages: List<ChatMessage>,
    val streaming: ChatMessage?,
    val profiles: List<ModelProfile>
)

private data class WorkspaceMetaData(
    val skills: List<PromptSkill>,
    val providerConfigs: List<ProviderConfigState>,
    val budgetStatus: BudgetStatus,
    val activeRepo: GitHubRepo?,
    val activeBranch: String?,
    val activeFile: RepoFileContent?,
    val stagedChanges: Map<String, StagedFileChange>
)

class WorkspaceViewModel(
    private val aiChatRepository: AiChatRepository,
    private val vaultRepository: VaultRepository,
    private val promptSkillRepository: PromptSkillRepository,
    private val stagingRepository: WorkspaceStagingRepository,
    private val gitHubRepository: GitHubRepository
) : ViewModel() {

    private val _composerText = MutableStateFlow("")
    val composerTextFlow: StateFlow<String> = _composerText.asStateFlow()
    private val statusBanner = MutableStateFlow<String?>(null)
    private var streamingJob: Job? = null

    init {
        viewModelScope.launch {
            vaultRepository.ensureSeeded()
            promptSkillRepository.ensureSeeded()
            aiChatRepository.ensureDefaultSession()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val activeMessagesFlow = aiChatRepository.activeSessionId.flatMapLatest { id ->
        if (id.isNullOrBlank()) flowOf(emptyList()) else aiChatRepository.observeMessages(id)
    }

    private val coreDataFlow = combine(
        aiChatRepository.sessions,
        aiChatRepository.activeSessionId,
        activeMessagesFlow,
        aiChatRepository.streamingMessage,
        vaultRepository.profiles
    ) { sessions, activeId, messages, streaming, profiles ->
        WorkspaceCoreData(sessions, activeId, messages, streaming, profiles)
    }

    private val repoContextFlow = combine(
        stagingRepository.activeRepo,
        stagingRepository.activeBranch,
        stagingRepository.activeFile,
        stagingRepository.stagedChanges
    ) { repo, branch, file, staged ->
        Quad(repo, branch, file, staged)
    }

    private val metaDataFlow = combine(
        promptSkillRepository.skills,
        vaultRepository.providerConfigs,
        vaultRepository.budgetStatus,
        repoContextFlow
    ) { skills, configs, budget, repoQuad ->
        WorkspaceMetaData(
            skills = skills,
            providerConfigs = configs,
            budgetStatus = budget,
            activeRepo = repoQuad.first,
            activeBranch = repoQuad.second,
            activeFile = repoQuad.third,
            stagedChanges = repoQuad.fourth
        )
    }

    val uiState: StateFlow<WorkspaceUiState> = combine(
        coreDataFlow,
        metaDataFlow,
        statusBanner
    ) { core, meta, banner ->
        val activeSession = core.sessions.firstOrNull { it.id == core.activeSessionId }
            ?: core.sessions.firstOrNull()
        val activeProfile = core.profiles.firstOrNull { it.id == activeSession?.activeProfileId }
            ?: core.profiles.firstOrNull()

        WorkspaceUiState(
            sessions = core.sessions,
            activeSession = activeSession,
            messages = core.messages,
            streamingMessage = core.streaming,
            profiles = core.profiles,
            activeProfile = activeProfile,
            allSkills = meta.skills,
            providerConfigs = meta.providerConfigs,
            budgetStatus = meta.budgetStatus,
            activeRepo = meta.activeRepo,
            activeBranch = meta.activeBranch,
            activeFile = meta.activeFile,
            stagedChangesCount = meta.stagedChanges.size,
            isSending = core.streaming != null,
            statusBanner = banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WorkspaceUiState()
    )

    fun updateComposerText(value: String) {
        _composerText.value = value
    }

    fun dismissBanner() {
        statusBanner.value = null
    }

    fun sendPrompt() {
        val text = _composerText.value.trim()
        if (text.isEmpty() || streamingJob?.isActive == true) return
        val state = uiState.value
        val session = state.activeSession ?: return
        val profile = state.activeProfile ?: run {
            statusBanner.value = "Create or select a model profile in Vault first."
            return
        }

        val variables = TemplateContextVariables(
            repoFullName = state.activeRepo?.fullName,
            branch = state.activeBranch,
            filePath = state.activeFile?.path,
            filePreview = state.activeFile?.content?.take(6_000)
        )

        _composerText.value = ""
        streamingJob = viewModelScope.launch {
            val result = aiChatRepository.sendUserMessageAndStream(
                session = session,
                userText = text,
                profile = profile,
                allSkills = state.allSkills,
                contextVariables = variables
            )
            result.onSuccess { msg ->
                val artifacts = DiffAndCodeParser.parseMarkdownResponse(msg.content, msg.id.take(6))
                if (!artifacts.isEmpty) {
                    stagingRepository.loadArtifactsIntoViewer(
                        diffs = artifacts.diffs,
                        codeBlocks = artifacts.codeBlocks,
                        sourceLabel = "AI: ${profile.name}"
                    )
                }
            }.onFailure { err ->
                if (err !is kotlinx.coroutines.CancellationException) {
                    statusBanner.value = err.message ?: "Failed to complete request."
                }
            }
        }
    }

    fun stopStreaming() {
        streamingJob?.cancel()
        streamingJob = null
    }

    fun switchProfile(profileId: String) {
        val sessionId = uiState.value.activeSession?.id ?: return
        viewModelScope.launch {
            aiChatRepository.updateSessionProfile(sessionId, profileId)
        }
    }

    fun toggleSkill(skillId: String) {
        val sessionId = uiState.value.activeSession?.id ?: return
        viewModelScope.launch {
            aiChatRepository.toggleSkillForSession(sessionId, skillId)
        }
    }

    fun injectTemplateIntoComposer(skill: PromptSkill) {
        val state = uiState.value
        val variables = TemplateContextVariables(
            repoFullName = state.activeRepo?.fullName,
            branch = state.activeBranch,
            filePath = state.activeFile?.path,
            filePreview = state.activeFile?.content?.take(4_000)
        )
        val rendered = PromptTemplateRenderer.renderTemplate(skill.content, variables)
        val prefix = _composerText.value.trimEnd()
        _composerText.value = if (prefix.isEmpty()) rendered else "$prefix\n\n$rendered"
        statusBanner.value = "Inserted template '${skill.title}' into composer."
    }

    fun attachActiveFileContext() {
        val file = uiState.value.activeFile ?: run {
            statusBanner.value = "Open a file from GitHub Bridge first."
            return
        }
        val snippet = buildString {
            appendLine("File: `${file.path}` (branch: `${file.branch}`)")
            appendLine("```${file.path.substringAfterLast('.', "")}")
            appendLine(file.content.take(5_000))
            appendLine("```")
        }
        val prefix = _composerText.value.trimEnd()
        _composerText.value = if (prefix.isEmpty()) snippet else "$prefix\n\n$snippet"
    }

    fun createNewSession() {
        viewModelScope.launch {
            val activeProfileId = uiState.value.activeProfile?.id ?: "profile_fast_edit"
            aiChatRepository.createSession(
                title = "New Session",
                profileId = activeProfileId
            )
        }
    }

    fun selectSession(sessionId: String) {
        viewModelScope.launch {
            aiChatRepository.selectSession(sessionId)
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            aiChatRepository.deleteSession(sessionId)
        }
    }

    fun clearActiveSessionHistory() {
        val sessionId = uiState.value.activeSession?.id ?: return
        viewModelScope.launch {
            aiChatRepository.clearSessionHistory(sessionId)
        }
    }

    fun openMessageArtifactsInViewer(message: ChatMessage, onNavigateToDiffs: () -> Unit) {
        val artifacts = DiffAndCodeParser.parseMarkdownResponse(message.content, message.id.take(6))
        stagingRepository.loadArtifactsIntoViewer(
            diffs = artifacts.diffs,
            codeBlocks = artifacts.codeBlocks,
            sourceLabel = "AI (${message.modelId ?: "Response"})"
        )
        onNavigateToDiffs()
    }

    fun applyDiffDirectly(diffFile: ParsedDiffFile) {
        viewModelScope.launch {
            val repo = uiState.value.activeRepo
            val branch = uiState.value.activeBranch ?: repo?.defaultBranch ?: "main"
            val result = stagingRepository.applyDiffToWorkspace(diffFile) { path ->
                if (repo == null) {
                    Result.failure(IllegalStateException("No GitHub repository connected"))
                } else {
                    gitHubRepository.getFileContent(repo.owner, repo.name, path, branch)
                }
            }
            statusBanner.value = when (result) {
                is ApplyDiffResult.Success ->
                    "Staged '${result.targetPath}' (${result.hunksApplied} hunk(s) applied). Review & commit in GitHub Bridge."
                is ApplyDiffResult.Failure -> result.reason
            }
        }
    }

    fun applyCodeBlockDirectly(block: ParsedCodeBlock, targetPath: String) {
        if (targetPath.isBlank()) {
            statusBanner.value = "Provide a target file path before applying."
            return
        }
        viewModelScope.launch {
            val repo = uiState.value.activeRepo
            val branch = uiState.value.activeBranch ?: repo?.defaultBranch ?: "main"
            val staged = stagingRepository.applyCodeBlockToWorkspace(targetPath, block.code) { path ->
                if (repo == null) {
                    Result.failure(IllegalStateException("No GitHub repository connected"))
                } else {
                    gitHubRepository.getFileContent(repo.owner, repo.name, path, branch)
                }
            }
            statusBanner.value = "Staged '${staged.path}' (${staged.changeType.label}). Ready to commit in GitHub Bridge."
        }
    }

    private data class Quad<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )
}
