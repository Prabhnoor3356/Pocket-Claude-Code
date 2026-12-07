package com.pocketforge.app.data.repository

import com.pocketforge.app.domain.model.ApplyDiffResult
import com.pocketforge.app.domain.model.FileChangeStatus
import com.pocketforge.app.domain.model.GitHubRepo
import com.pocketforge.app.domain.model.ParsedCodeBlock
import com.pocketforge.app.domain.model.ParsedDiffFile
import com.pocketforge.app.domain.model.RepoFileContent
import com.pocketforge.app.domain.model.StagedFileChange
import com.pocketforge.app.domain.parser.DiffAndCodeParser
import com.pocketforge.app.domain.parser.UnifiedDiffApplier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class WorkspaceStagingRepository {

    private val _activeRepo = MutableStateFlow<GitHubRepo?>(null)
    val activeRepo: StateFlow<GitHubRepo?> = _activeRepo.asStateFlow()

    private val _activeBranch = MutableStateFlow<String?>(null)
    val activeBranch: StateFlow<String?> = _activeBranch.asStateFlow()

    private val _activeFile = MutableStateFlow<RepoFileContent?>(null)
    val activeFile: StateFlow<RepoFileContent?> = _activeFile.asStateFlow()

    private val _stagedChanges = MutableStateFlow<Map<String, StagedFileChange>>(emptyMap())
    val stagedChanges: StateFlow<Map<String, StagedFileChange>> = _stagedChanges.asStateFlow()

    private val _inspectorDiffs = MutableStateFlow<List<ParsedDiffFile>>(emptyList())
    val inspectorDiffs: StateFlow<List<ParsedDiffFile>> = _inspectorDiffs.asStateFlow()

    private val _inspectorCodeBlocks = MutableStateFlow<List<ParsedCodeBlock>>(emptyList())
    val inspectorCodeBlocks: StateFlow<List<ParsedCodeBlock>> = _inspectorCodeBlocks.asStateFlow()

    private val _inspectorSourceLabel = MutableStateFlow("No artifacts loaded")
    val inspectorSourceLabel: StateFlow<String> = _inspectorSourceLabel.asStateFlow()

    fun setRepoContext(repo: GitHubRepo?, branch: String?) {
        val repoChanged = _activeRepo.value?.fullName != repo?.fullName
        _activeRepo.value = repo
        _activeBranch.value = branch ?: repo?.defaultBranch
        if (repoChanged) {
            _activeFile.value = null
            _stagedChanges.value = emptyMap()
        }
    }

    fun setActiveBranch(branch: String) {
        _activeBranch.value = branch
        _activeFile.value = null
    }

    fun setActiveFile(file: RepoFileContent?) {
        _activeFile.value = file
    }

    fun loadArtifactsIntoViewer(
        diffs: List<ParsedDiffFile>,
        codeBlocks: List<ParsedCodeBlock>,
        sourceLabel: String
    ) {
        _inspectorDiffs.value = diffs
        _inspectorCodeBlocks.value = codeBlocks
        _inspectorSourceLabel.value = sourceLabel
    }

    fun loadSingleCodeFileIntoViewer(file: RepoFileContent) {
        val extension = file.path.substringAfterLast('.', "text").lowercase()
        val language = when (extension) {
            "kt", "kts" -> "kotlin"
            "java" -> "java"
            "py" -> "python"
            "js", "jsx" -> "javascript"
            "ts", "tsx" -> "typescript"
            "yml", "yaml" -> "yaml"
            "json" -> "json"
            "xml" -> "xml"
            "md" -> "markdown"
            "sh" -> "bash"
            else -> extension
        }
        val block = ParsedCodeBlock(
            id = "repo_file_${file.sha}",
            language = language,
            filePathHint = file.path,
            code = file.content,
            lineCount = file.content.lines().size
        )
        _inspectorCodeBlocks.value = listOf(block)
        _inspectorSourceLabel.value = file.path
    }

    suspend fun applyDiffToWorkspace(
        diffFile: ParsedDiffFile,
        fetchRemoteFile: suspend (path: String) -> Result<RepoFileContent>
    ): ApplyDiffResult {
        val targetPath = diffFile.displayPath
        val branch = _activeBranch.value ?: _activeRepo.value?.defaultBranch ?: "main"
        val existingStaged = _stagedChanges.value[targetPath]

        var baseOriginal = existingStaged?.originalContent
        var currentWorkingContent = existingStaged?.updatedContent
        var baseSha = existingStaged?.baseSha

        if (currentWorkingContent == null) {
            val loadedFile = _activeFile.value?.takeIf { it.path == targetPath }
            if (loadedFile != null) {
                baseOriginal = loadedFile.content
                currentWorkingContent = loadedFile.content
                baseSha = loadedFile.sha
            } else if (diffFile.status == FileChangeStatus.ADDED) {
                baseOriginal = ""
                currentWorkingContent = ""
            } else {
                val fetched = fetchRemoteFile(targetPath)
                if (fetched.isSuccess) {
                    val file = fetched.getOrThrow()
                    baseOriginal = file.content
                    currentWorkingContent = file.content
                    baseSha = file.sha
                } else {
                    return ApplyDiffResult.Failure(
                        "Connect a repository in GitHub Bridge or open '$targetPath' first (${fetched.exceptionOrNull()?.message ?: "file not loaded"})."
                    )
                }
            }
        }

        val applyResult = UnifiedDiffApplier.apply(currentWorkingContent, diffFile)
        if (applyResult is ApplyDiffResult.Success) {
            val staged = StagedFileChange(
                path = targetPath,
                baseBranch = branch,
                baseSha = baseSha,
                originalContent = baseOriginal.orEmpty(),
                updatedContent = applyResult.patchedContent,
                changeType = existingStaged?.changeType ?: diffFile.status,
                updatedAt = System.currentTimeMillis()
            )
            _stagedChanges.update { it + (targetPath to staged) }
        }
        return applyResult
    }

    suspend fun applyCodeBlockToWorkspace(
        targetPath: String,
        newContent: String,
        fetchRemoteFile: suspend (path: String) -> Result<RepoFileContent>
    ): StagedFileChange {
        val cleanPath = targetPath.trim().removePrefix("/")
        val branch = _activeBranch.value ?: _activeRepo.value?.defaultBranch ?: "main"
        val existingStaged = _stagedChanges.value[cleanPath]

        var originalContent = existingStaged?.originalContent
        var baseSha = existingStaged?.baseSha
        var changeType = existingStaged?.changeType ?: FileChangeStatus.MODIFIED

        if (originalContent == null) {
            val loadedFile = _activeFile.value?.takeIf { it.path == cleanPath }
            if (loadedFile != null) {
                originalContent = loadedFile.content
                baseSha = loadedFile.sha
                changeType = FileChangeStatus.MODIFIED
            } else {
                val fetched = fetchRemoteFile(cleanPath)
                if (fetched.isSuccess) {
                    val file = fetched.getOrThrow()
                    originalContent = file.content
                    baseSha = file.sha
                    changeType = FileChangeStatus.MODIFIED
                } else {
                    originalContent = ""
                    changeType = FileChangeStatus.ADDED
                }
            }
        }

        val staged = StagedFileChange(
            path = cleanPath,
            baseBranch = branch,
            baseSha = baseSha,
            originalContent = originalContent,
            updatedContent = newContent,
            changeType = changeType,
            updatedAt = System.currentTimeMillis()
        )
        _stagedChanges.update { it + (cleanPath to staged) }
        return staged
    }

    fun unstageFile(path: String) {
        _stagedChanges.update { it - path }
    }

    fun clearStagedChanges() {
        _stagedChanges.value = emptyMap()
    }

    fun inspectStagedChangesInDiffViewer() {
        val diffs = _stagedChanges.value.values.flatMap { change ->
            val raw = UnifiedDiffApplier.createUnifiedDiff(
                path = change.path,
                originalContent = change.originalContent,
                updatedContent = change.updatedContent
            )
            if (raw.isBlank()) {
                emptyList()
            } else {
                DiffAndCodeParser.parseUnifiedDiff(raw, change.path, "staged")
            }
        }
        _inspectorDiffs.value = diffs
        _inspectorSourceLabel.value = "Staged Changes (${_stagedChanges.value.size})"
    }
}
