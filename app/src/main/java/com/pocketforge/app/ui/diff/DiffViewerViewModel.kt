package com.pocketforge.app.ui.diff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketforge.app.data.local.WorkspacePreferencesDataStore
import com.pocketforge.app.data.repository.GitHubRepository
import com.pocketforge.app.data.repository.WorkspaceStagingRepository
import com.pocketforge.app.domain.model.ApplyDiffResult
import com.pocketforge.app.domain.model.DiffViewMode
import com.pocketforge.app.domain.model.FileChangeStatus
import com.pocketforge.app.domain.model.GitHubRepo
import com.pocketforge.app.domain.model.ParsedCodeBlock
import com.pocketforge.app.domain.model.ParsedDiffFile
import com.pocketforge.app.domain.parser.DiffAndCodeParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DiffViewerUiState(
    val sourceLabel: String = "No artifacts loaded",
    val allDiffs: List<ParsedDiffFile> = emptyList(),
    val filteredDiffs: List<ParsedDiffFile> = emptyList(),
    val allCodeBlocks: List<ParsedCodeBlock> = emptyList(),
    val filteredCodeBlocks: List<ParsedCodeBlock> = emptyList(),
    val selectedDiffIndex: Int = 0,
    val selectedCodeIndex: Int = 0,
    val focusedHunkIndex: Int = 0,
    val viewMode: DiffViewMode = DiffViewMode.UNIFIED,
    val softWrap: Boolean = false,
    val searchQuery: String = "",
    val statusFilter: FileChangeStatus? = null,
    val stagedCount: Int = 0,
    val activeRepo: GitHubRepo? = null,
    val activeBranch: String? = null,
    val feedbackMessage: String? = null
)

private data class DiffFilters(
    val viewMode: DiffViewMode,
    val softWrap: Boolean,
    val searchQuery: String,
    val statusFilter: FileChangeStatus?,
    val selectedDiffIdx: Int,
    val selectedCodeIdx: Int,
    val focusedHunkIdx: Int
)

class DiffViewerViewModel(
    private val stagingRepository: WorkspaceStagingRepository,
    private val gitHubRepository: GitHubRepository,
    private val preferencesDataStore: WorkspacePreferencesDataStore
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val statusFilter = MutableStateFlow<FileChangeStatus?>(null)
    private val selectedDiffIndex = MutableStateFlow(0)
    private val selectedCodeIndex = MutableStateFlow(0)
    private val focusedHunkIndex = MutableStateFlow(0)
    private val feedbackMessage = MutableStateFlow<String?>(null)

    private val filterFlow = combine(
        preferencesDataStore.preferredDiffViewMode,
        preferencesDataStore.softWrapCode,
        searchQuery,
        statusFilter
    ) { mode, wrap, query, status ->
        DiffFilters(
            viewMode = mode,
            softWrap = wrap,
            searchQuery = query,
            statusFilter = status,
            selectedDiffIdx = 0,
            selectedCodeIdx = 0,
            focusedHunkIdx = 0
        )
    }

    private val indicesFlow = combine(
        selectedDiffIndex,
        selectedCodeIndex,
        focusedHunkIndex
    ) { d, c, h -> Triple(d, c, h) }

    private val inspectorSourceFlow = combine(
        stagingRepository.inspectorDiffs,
        stagingRepository.inspectorCodeBlocks,
        stagingRepository.inspectorSourceLabel,
        stagingRepository.stagedChanges
    ) { diffs, blocks, label, staged ->
        Quad(diffs, blocks, label, staged)
    }

    private val repoMetaFlow = combine(
        stagingRepository.activeRepo,
        stagingRepository.activeBranch,
        feedbackMessage
    ) { repo, branch, msg -> Triple(repo, branch, msg) }

    val uiState: StateFlow<DiffViewerUiState> = combine(
        inspectorSourceFlow,
        filterFlow,
        indicesFlow,
        repoMetaFlow
    ) { source, filters, indices, repoMeta ->
        val diffs = source.first
        val blocks = source.second
        val query = filters.searchQuery.trim().lowercase()

        val filteredDiffs = diffs.filter { file ->
            val matchesStatus = filters.statusFilter == null || file.status == filters.statusFilter
            val matchesQuery = query.isEmpty() ||
                file.displayPath.lowercase().contains(query) ||
                file.rawPatch.lowercase().contains(query)
            matchesStatus && matchesQuery
        }

        val filteredBlocks = blocks.filter { block ->
            query.isEmpty() ||
                (block.filePathHint?.lowercase()?.contains(query) == true) ||
                block.language.lowercase().contains(query) ||
                block.code.lowercase().contains(query)
        }

        val effectiveMode = when {
            filters.viewMode != DiffViewMode.CODE_BLOCKS && filteredDiffs.isEmpty() && filteredBlocks.isNotEmpty() ->
                DiffViewMode.CODE_BLOCKS
            else -> filters.viewMode
        }

        val safeDiffIdx = if (filteredDiffs.isEmpty()) 0 else indices.first.coerceIn(0, filteredDiffs.lastIndex)
        val safeCodeIdx = if (filteredBlocks.isEmpty()) 0 else indices.second.coerceIn(0, filteredBlocks.lastIndex)
        val currentHunkCount = filteredDiffs.getOrNull(safeDiffIdx)?.hunks?.size ?: 0
        val safeHunkIdx = if (currentHunkCount == 0) 0 else indices.third.coerceIn(0, currentHunkCount - 1)

        DiffViewerUiState(
            sourceLabel = source.third,
            allDiffs = diffs,
            filteredDiffs = filteredDiffs,
            allCodeBlocks = blocks,
            filteredCodeBlocks = filteredBlocks,
            selectedDiffIndex = safeDiffIdx,
            selectedCodeIndex = safeCodeIdx,
            focusedHunkIndex = safeHunkIdx,
            viewMode = effectiveMode,
            softWrap = filters.softWrap,
            searchQuery = filters.searchQuery,
            statusFilter = filters.statusFilter,
            stagedCount = source.fourth.size,
            activeRepo = repoMeta.first,
            activeBranch = repoMeta.second,
            feedbackMessage = repoMeta.third
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DiffViewerUiState()
    )

    fun setViewMode(mode: DiffViewMode) {
        viewModelScope.launch {
            preferencesDataStore.setDiffViewMode(mode)
        }
    }

    fun toggleUnifiedVsSideBySide() {
        val next = if (uiState.value.viewMode == DiffViewMode.SIDE_BY_SIDE) {
            DiffViewMode.UNIFIED
        } else {
            DiffViewMode.SIDE_BY_SIDE
        }
        setViewMode(next)
    }

    fun toggleSoftWrap() {
        viewModelScope.launch {
            preferencesDataStore.setSoftWrapCode(!uiState.value.softWrap)
        }
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setStatusFilter(status: FileChangeStatus?) {
        statusFilter.value = status
    }

    fun selectDiffFile(index: Int) {
        selectedDiffIndex.value = index
        focusedHunkIndex.value = 0
    }

    fun selectCodeBlock(index: Int) {
        selectedCodeIndex.value = index
    }

    fun cycleSelectedItem(delta: Int) {
        val state = uiState.value
        if (state.viewMode == DiffViewMode.CODE_BLOCKS && state.filteredCodeBlocks.isNotEmpty()) {
            val size = state.filteredCodeBlocks.size
            selectedCodeIndex.value = ((state.selectedCodeIndex + delta) % size + size) % size
        } else if (state.filteredDiffs.isNotEmpty()) {
            val size = state.filteredDiffs.size
            selectedDiffIndex.value = ((state.selectedDiffIndex + delta) % size + size) % size
            focusedHunkIndex.value = 0
        }
    }

    fun jumpHunk(delta: Int) {
        val state = uiState.value
        val hunkCount = state.filteredDiffs.getOrNull(state.selectedDiffIndex)?.hunks?.size ?: return
        if (hunkCount <= 0) return
        focusedHunkIndex.value = (state.focusedHunkIndex + delta).coerceIn(0, hunkCount - 1)
    }

    fun inspectRawSnippet(rawInput: String) {
        val artifacts = DiffAndCodeParser.parseMarkdownResponse(rawInput, "pasted")
        if (artifacts.isEmpty && rawInput.isNotBlank()) {
            val fallbackBlock = ParsedCodeBlock(
                id = "pasted_plain",
                language = "text",
                filePathHint = null,
                code = rawInput,
                lineCount = rawInput.lines().size
            )
            stagingRepository.loadArtifactsIntoViewer(emptyList(), listOf(fallbackBlock), "Pasted Snippet")
        } else {
            stagingRepository.loadArtifactsIntoViewer(artifacts.diffs, artifacts.codeBlocks, "Pasted Diff / Code")
        }
        selectedDiffIndex.value = 0
        selectedCodeIndex.value = 0
        focusedHunkIndex.value = 0
    }

    fun loadStagedChanges() {
        stagingRepository.inspectStagedChangesInDiffViewer()
        selectedDiffIndex.value = 0
        focusedHunkIndex.value = 0
    }

    fun applyDiff(diffFile: ParsedDiffFile) {
        viewModelScope.launch {
            val repo = uiState.value.activeRepo
            val branch = uiState.value.activeBranch ?: repo?.defaultBranch ?: "main"
            val result = stagingRepository.applyDiffToWorkspace(diffFile) { path ->
                if (repo == null) {
                    Result.failure(IllegalStateException("No repository connected in GitHub Bridge"))
                } else {
                    gitHubRepository.getFileContent(repo.owner, repo.name, path, branch)
                }
            }
            feedbackMessage.value = when (result) {
                is ApplyDiffResult.Success ->
                    "Applied ${result.hunksApplied} hunk(s) to '${result.targetPath}' in Staged Changes."
                is ApplyDiffResult.Failure -> result.reason
            }
        }
    }

    fun applyCodeBlock(block: ParsedCodeBlock, targetPath: String) {
        if (targetPath.isBlank()) {
            feedbackMessage.value = "Enter a repository file path to stage this code block."
            return
        }
        viewModelScope.launch {
            val repo = uiState.value.activeRepo
            val branch = uiState.value.activeBranch ?: repo?.defaultBranch ?: "main"
            val staged = stagingRepository.applyCodeBlockToWorkspace(targetPath, block.code) { path ->
                if (repo == null) {
                    Result.failure(IllegalStateException("No repository connected in GitHub Bridge"))
                } else {
                    gitHubRepository.getFileContent(repo.owner, repo.name, path, branch)
                }
            }
            feedbackMessage.value = "Staged '${staged.path}' (${staged.changeType.label})."
        }
    }

    fun dismissFeedback() {
        feedbackMessage.value = null
    }

    private data class Quad<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )
}
