package com.pocketforge.app.ui.github

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketforge.app.data.local.WorkspacePreferencesDataStore
import com.pocketforge.app.data.repository.GitHubRepository
import com.pocketforge.app.data.repository.VaultRepository
import com.pocketforge.app.data.repository.WorkspaceStagingRepository
import com.pocketforge.app.domain.model.GitHubArtifact
import com.pocketforge.app.domain.model.GitHubBranch
import com.pocketforge.app.domain.model.GitHubPullRequestSummary
import com.pocketforge.app.domain.model.GitHubRepo
import com.pocketforge.app.domain.model.GitHubUser
import com.pocketforge.app.domain.model.GitHubWorkflow
import com.pocketforge.app.domain.model.GitHubWorkflowJob
import com.pocketforge.app.domain.model.GitHubWorkflowRun
import com.pocketforge.app.domain.model.RepoFileContent
import com.pocketforge.app.domain.model.RepoTreeItem
import com.pocketforge.app.domain.model.StagedFileChange
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class GitHubSection(val label: String) {
    REPOS("Repos & Files"),
    CHANGES("Commit & PR"),
    ACTIONS("Actions CI")
}

data class GitHubBridgeUiState(
    val hasPat: Boolean = false,
    val patMasked: String = "Not configured",
    val authenticatedUser: GitHubUser? = null,
    val selectedSection: GitHubSection = GitHubSection.REPOS,
    val repositories: List<GitHubRepo> = emptyList(),
    val repoSearchQuery: String = "",
    val activeRepo: GitHubRepo? = null,
    val branches: List<GitHubBranch> = emptyList(),
    val activeBranch: String? = null,
    val treeItems: List<RepoTreeItem> = emptyList(),
    val treeSearchQuery: String = "",
    val activeFile: RepoFileContent? = null,
    val pullRequests: List<GitHubPullRequestSummary> = emptyList(),
    val stagedChanges: List<StagedFileChange> = emptyList(),
    val workflows: List<GitHubWorkflow> = emptyList(),
    val workflowRuns: List<GitHubWorkflowRun> = emptyList(),
    val selectedRunId: Long? = null,
    val selectedRunJobs: List<GitHubWorkflowJob> = emptyList(),
    val selectedRunArtifacts: List<GitHubArtifact> = emptyList(),
    val autoPollActions: Boolean = true,
    val isLoading: Boolean = false,
    val statusBanner: String? = null,
    val errorBanner: String? = null
)

private data class GitHubInternalData(
    val selectedSection: GitHubSection = GitHubSection.REPOS,
    val user: GitHubUser? = null,
    val repos: List<GitHubRepo> = emptyList(),
    val repoSearch: String = "",
    val branches: List<GitHubBranch> = emptyList(),
    val treeItems: List<RepoTreeItem> = emptyList(),
    val treeSearch: String = "",
    val pullRequests: List<GitHubPullRequestSummary> = emptyList(),
    val workflows: List<GitHubWorkflow> = emptyList(),
    val runs: List<GitHubWorkflowRun> = emptyList(),
    val selectedRunId: Long? = null,
    val selectedRunJobs: List<GitHubWorkflowJob> = emptyList(),
    val selectedRunArtifacts: List<GitHubArtifact> = emptyList(),
    val isLoading: Boolean = false,
    val statusBanner: String? = null,
    val errorBanner: String? = null
)

class GitHubBridgeViewModel(
    private val gitHubRepository: GitHubRepository,
    private val vaultRepository: VaultRepository,
    private val stagingRepository: WorkspaceStagingRepository,
    private val preferencesDataStore: WorkspacePreferencesDataStore
) : ViewModel() {

    private val internalState = MutableStateFlow(GitHubInternalData())
    private var pollJob: Job? = null

    private val stagingFlow = combine(
        stagingRepository.activeRepo,
        stagingRepository.activeBranch,
        stagingRepository.activeFile,
        stagingRepository.stagedChanges
    ) { repo, branch, file, staged ->
        Quad(repo, branch, file, staged)
    }

    private val authAndPrefFlow = combine(
        vaultRepository.hasGitHubPat,
        vaultRepository.githubPatMasked,
        preferencesDataStore.autoPollActions
    ) { hasPat, masked, autoPoll ->
        Triple(hasPat, masked, autoPoll)
    }

    val uiState: StateFlow<GitHubBridgeUiState> = combine(
        authAndPrefFlow,
        stagingFlow,
        internalState
    ) { authPref, staging, data ->
        val repoQuery = data.repoSearch.trim().lowercase()
        val filteredRepos = if (repoQuery.isEmpty()) {
            data.repos
        } else {
            data.repos.filter {
                it.fullName.lowercase().contains(repoQuery) ||
                    (it.description?.lowercase()?.contains(repoQuery) == true)
            }
        }

        val treeQuery = data.treeSearch.trim().lowercase()
        val filteredTree = if (treeQuery.isEmpty()) {
            data.treeItems
        } else {
            data.treeItems.filter { it.path.lowercase().contains(treeQuery) }
        }

        GitHubBridgeUiState(
            hasPat = authPref.first,
            patMasked = authPref.second,
            authenticatedUser = data.user,
            selectedSection = data.selectedSection,
            repositories = filteredRepos,
            repoSearchQuery = data.repoSearch,
            activeRepo = staging.first,
            branches = data.branches,
            activeBranch = staging.second,
            treeItems = filteredTree,
            treeSearchQuery = data.treeSearch,
            activeFile = staging.third,
            pullRequests = data.pullRequests,
            stagedChanges = staging.fourth.values.sortedBy { it.path },
            workflows = data.workflows,
            workflowRuns = data.runs,
            selectedRunId = data.selectedRunId,
            selectedRunJobs = data.selectedRunJobs,
            selectedRunArtifacts = data.selectedRunArtifacts,
            autoPollActions = authPref.third,
            isLoading = data.isLoading,
            statusBanner = data.statusBanner,
            errorBanner = data.errorBanner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GitHubBridgeUiState()
    )

    init {
        viewModelScope.launch {
            vaultRepository.awaitReady()
            if (vaultRepository.getGitHubPat().isNotBlank()) {
                connectAndLoadRepos()
            }
        }
    }

    fun selectSection(section: GitHubSection) {
        internalState.update { it.copy(selectedSection = section) }
    }

    fun setRepoSearchQuery(query: String) {
        internalState.update { it.copy(repoSearch = query) }
    }

    fun setTreeSearchQuery(query: String) {
        internalState.update { it.copy(treeSearch = query) }
    }

    fun dismissBanners() {
        internalState.update { it.copy(statusBanner = null, errorBanner = null) }
    }

    fun saveAndConnectPat(token: String) {
        vaultRepository.saveGitHubPat(token)
        if (token.isBlank()) {
            internalState.update {
                it.copy(
                    user = null,
                    repos = emptyList(),
                    statusBanner = "GitHub token cleared."
                )
            }
            return
        }
        connectAndLoadRepos()
    }

    fun connectAndLoadRepos() {
        viewModelScope.launch {
            internalState.update { it.copy(isLoading = true, errorBanner = null) }
            val userRes = gitHubRepository.getAuthenticatedUser()
            if (userRes.isFailure) {
                internalState.update {
                    it.copy(
                        isLoading = false,
                        errorBanner = userRes.exceptionOrNull()?.message ?: "Authentication failed"
                    )
                }
                return@launch
            }
            val reposRes = gitHubRepository.listRepositories()
            internalState.update {
                it.copy(
                    user = userRes.getOrNull(),
                    repos = reposRes.getOrDefault(emptyList()),
                    isLoading = false,
                    errorBanner = reposRes.exceptionOrNull()?.message,
                    statusBanner = "Connected as @${userRes.getOrThrow().login}"
                )
            }
        }
    }

    fun selectRepository(repo: GitHubRepo) {
        stagingRepository.setRepoContext(repo, repo.defaultBranch)
        viewModelScope.launch {
            preferencesDataStore.setLastRepo(repo.fullName, repo.defaultBranch)
            loadRepositoryDetails(repo, repo.defaultBranch)
        }
    }

    fun clearSelectedRepo() {
        stagingRepository.setRepoContext(null, null)
        internalState.update {
            it.copy(
                branches = emptyList(),
                treeItems = emptyList(),
                pullRequests = emptyList(),
                workflows = emptyList(),
                runs = emptyList(),
                selectedRunId = null,
                selectedRunJobs = emptyList(),
                selectedRunArtifacts = emptyList()
            )
        }
    }

    fun selectBranch(branchName: String) {
        val repo = stagingRepository.activeRepo.value ?: return
        stagingRepository.setActiveBranch(branchName)
        viewModelScope.launch {
            preferencesDataStore.setLastRepo(repo.fullName, branchName)
            loadTreeForBranch(repo, branchName)
        }
    }

    private suspend fun loadRepositoryDetails(repo: GitHubRepo, branch: String) {
        internalState.update { it.copy(isLoading = true, errorBanner = null) }
        val branchesRes = gitHubRepository.listBranches(repo.owner, repo.name)
        val treeRes = gitHubRepository.getRepositoryTree(repo.owner, repo.name, branch)
        val prsRes = gitHubRepository.listPullRequests(repo.owner, repo.name)
        val workflowsRes = gitHubRepository.listWorkflows(repo.owner, repo.name)
        val runsRes = gitHubRepository.listWorkflowRuns(repo.owner, repo.name)

        val runs = runsRes.getOrDefault(emptyList())
        internalState.update {
            it.copy(
                branches = branchesRes.getOrDefault(emptyList()),
                treeItems = treeRes.getOrDefault(emptyList()),
                pullRequests = prsRes.getOrDefault(emptyList()),
                workflows = workflowsRes.getOrDefault(emptyList()),
                runs = runs,
                selectedRunId = null,
                selectedRunJobs = emptyList(),
                selectedRunArtifacts = emptyList(),
                isLoading = false,
                errorBanner = treeRes.exceptionOrNull()?.message ?: branchesRes.exceptionOrNull()?.message
            )
        }
        maybeStartRunPolling(runs)
    }

    private suspend fun loadTreeForBranch(repo: GitHubRepo, branch: String) {
        internalState.update { it.copy(isLoading = true, errorBanner = null) }
        val treeRes = gitHubRepository.getRepositoryTree(repo.owner, repo.name, branch)
        internalState.update {
            it.copy(
                treeItems = treeRes.getOrDefault(emptyList()),
                isLoading = false,
                errorBanner = treeRes.exceptionOrNull()?.message
            )
        }
    }

    fun openFileInViewer(path: String, onOpenDiffViewer: () -> Unit) {
        val repo = stagingRepository.activeRepo.value ?: return
        val branch = stagingRepository.activeBranch.value ?: repo.defaultBranch
        viewModelScope.launch {
            internalState.update { it.copy(isLoading = true, errorBanner = null) }
            val fileRes = gitHubRepository.getFileContent(repo.owner, repo.name, path, branch)
            fileRes.onSuccess { content ->
                stagingRepository.setActiveFile(content)
                stagingRepository.loadSingleCodeFileIntoViewer(content)
                internalState.update {
                    it.copy(
                        isLoading = false,
                        statusBanner = "Loaded '$path' into viewer & Workspace context."
                    )
                }
                onOpenDiffViewer()
            }.onFailure { err ->
                internalState.update {
                    it.copy(
                        isLoading = false,
                        errorBanner = err.message ?: "Failed to load file"
                    )
                }
            }
        }
    }

    fun inspectPullRequestDiff(pr: GitHubPullRequestSummary, onOpenDiffViewer: () -> Unit) {
        val repo = stagingRepository.activeRepo.value ?: return
        viewModelScope.launch {
            internalState.update { it.copy(isLoading = true, errorBanner = null) }
            val diffsRes = gitHubRepository.getPullRequestDiffs(repo.owner, repo.name, pr.number)
            diffsRes.onSuccess { diffs ->
                stagingRepository.loadArtifactsIntoViewer(
                    diffs = diffs,
                    codeBlocks = emptyList(),
                    sourceLabel = "PR #${pr.number}: ${pr.headRef} -> ${pr.baseRef}"
                )
                internalState.update { it.copy(isLoading = false) }
                onOpenDiffViewer()
            }.onFailure { err ->
                internalState.update {
                    it.copy(isLoading = false, errorBanner = err.message ?: "Failed to load PR diff")
                }
            }
        }
    }

    fun compareBranchWithDefault(branchName: String, onOpenDiffViewer: () -> Unit) {
        val repo = stagingRepository.activeRepo.value ?: return
        viewModelScope.launch {
            internalState.update { it.copy(isLoading = true, errorBanner = null) }
            val diffsRes = gitHubRepository.compareBranchesDiffs(
                owner = repo.owner,
                repo = repo.name,
                baseBranch = repo.defaultBranch,
                headBranch = branchName
            )
            diffsRes.onSuccess { diffs ->
                stagingRepository.loadArtifactsIntoViewer(
                    diffs = diffs,
                    codeBlocks = emptyList(),
                    sourceLabel = "Compare ${repo.defaultBranch}...$branchName"
                )
                internalState.update { it.copy(isLoading = false) }
                onOpenDiffViewer()
            }.onFailure { err ->
                internalState.update {
                    it.copy(isLoading = false, errorBanner = err.message ?: "Compare failed")
                }
            }
        }
    }

    fun unstageFile(path: String) {
        stagingRepository.unstageFile(path)
    }

    fun inspectStagedDiffs(onOpenDiffViewer: () -> Unit) {
        stagingRepository.inspectStagedChangesInDiffViewer()
        onOpenDiffViewer()
    }

    fun commitStagedChanges(
        commitMessage: String,
        targetBranch: String,
        createNewBranch: Boolean
    ) {
        val repo = stagingRepository.activeRepo.value ?: return
        val baseBranch = stagingRepository.activeBranch.value ?: repo.defaultBranch
        val changes = stagingRepository.stagedChanges.value.values.toList()
        if (changes.isEmpty()) {
            internalState.update { it.copy(errorBanner = "No staged changes to commit.") }
            return
        }

        viewModelScope.launch {
            internalState.update { it.copy(isLoading = true, errorBanner = null) }
            val res = gitHubRepository.commitStagedChanges(
                owner = repo.owner,
                repo = repo.name,
                baseBranch = baseBranch,
                targetBranch = targetBranch.ifBlank { baseBranch },
                createNewBranch = createNewBranch,
                commitMessage = commitMessage,
                stagedChanges = changes
            )
            res.onSuccess { commit ->
                stagingRepository.clearStagedChanges()
                stagingRepository.setActiveBranch(commit.branch)
                val runs = gitHubRepository.listWorkflowRuns(repo.owner, repo.name).getOrDefault(emptyList())
                val branches = gitHubRepository.listBranches(repo.owner, repo.name).getOrDefault(emptyList())
                internalState.update {
                    it.copy(
                        branches = branches,
                        runs = runs,
                        isLoading = false,
                        statusBanner = "Committed ${commit.filesCommitted} file(s) to ${commit.branch} (${commit.commitSha.take(7)})."
                    )
                }
                maybeStartRunPolling(runs)
            }.onFailure { err ->
                internalState.update {
                    it.copy(isLoading = false, errorBanner = err.message ?: "Commit failed")
                }
            }
        }
    }

    fun commitAndOpenPullRequest(
        commitMessage: String,
        newBranchName: String,
        baseBranch: String,
        prTitle: String,
        prBody: String
    ) {
        val repo = stagingRepository.activeRepo.value ?: return
        val changes = stagingRepository.stagedChanges.value.values.toList()
        if (changes.isEmpty()) {
            internalState.update { it.copy(errorBanner = "No staged changes to commit.") }
            return
        }
        val headBranch = newBranchName.trim()
        if (headBranch.isEmpty() || headBranch == baseBranch) {
            internalState.update { it.copy(errorBanner = "Provide a distinct feature branch name for the PR.") }
            return
        }

        viewModelScope.launch {
            internalState.update { it.copy(isLoading = true, errorBanner = null) }
            val commitRes = gitHubRepository.commitStagedChanges(
                owner = repo.owner,
                repo = repo.name,
                baseBranch = baseBranch,
                targetBranch = headBranch,
                createNewBranch = true,
                commitMessage = commitMessage,
                stagedChanges = changes
            )
            if (commitRes.isFailure) {
                internalState.update {
                    it.copy(
                        isLoading = false,
                        errorBanner = commitRes.exceptionOrNull()?.message ?: "Failed to commit branch"
                    )
                }
                return@launch
            }

            val prRes = gitHubRepository.createPullRequest(
                owner = repo.owner,
                repo = repo.name,
                title = prTitle.ifBlank { commitMessage },
                body = prBody.ifBlank { "Created via PocketForge Android Workspace" },
                headBranch = headBranch,
                baseBranch = baseBranch
            )
            prRes.onSuccess { pr ->
                stagingRepository.clearStagedChanges()
                val prs = gitHubRepository.listPullRequests(repo.owner, repo.name).getOrDefault(emptyList())
                val runs = gitHubRepository.listWorkflowRuns(repo.owner, repo.name).getOrDefault(emptyList())
                internalState.update {
                    it.copy(
                        pullRequests = prs,
                        runs = runs,
                        isLoading = false,
                        statusBanner = "Opened PR #${pr.number}: ${pr.title}"
                    )
                }
                maybeStartRunPolling(runs)
            }.onFailure { err ->
                internalState.update {
                    it.copy(isLoading = false, errorBanner = err.message ?: "Branch committed, PR creation failed")
                }
            }
        }
    }

    fun refreshActions() {
        val repo = stagingRepository.activeRepo.value ?: return
        viewModelScope.launch {
            internalState.update { it.copy(isLoading = true, errorBanner = null) }
            val workflowsRes = gitHubRepository.listWorkflows(repo.owner, repo.name)
            val runsRes = gitHubRepository.listWorkflowRuns(repo.owner, repo.name)
            val runs = runsRes.getOrDefault(emptyList())
            internalState.update {
                it.copy(
                    workflows = workflowsRes.getOrDefault(it.workflows),
                    runs = runs,
                    isLoading = false,
                    errorBanner = runsRes.exceptionOrNull()?.message
                )
            }
            val selectedId = internalState.value.selectedRunId
            if (selectedId != null) {
                loadRunDetails(selectedId)
            }
            maybeStartRunPolling(runs)
        }
    }

    fun triggerWorkflowDispatch(
        workflow: GitHubWorkflow,
        ref: String,
        inputs: Map<String, String> = emptyMap()
    ) {
        val repo = stagingRepository.activeRepo.value ?: return
        viewModelScope.launch {
            internalState.update { it.copy(isLoading = true, errorBanner = null) }
            val res = gitHubRepository.dispatchWorkflow(
                owner = repo.owner,
                repo = repo.name,
                workflowId = workflow.id,
                ref = ref,
                inputs = inputs
            )
            res.onSuccess {
                delay(1_500)
                val runs = gitHubRepository.listWorkflowRuns(repo.owner, repo.name).getOrDefault(emptyList())
                internalState.update {
                    it.copy(
                        runs = runs,
                        isLoading = false,
                        statusBanner = "Dispatched '${workflow.name}' on branch '$ref'."
                    )
                }
                maybeStartRunPolling(runs)
            }.onFailure { err ->
                internalState.update {
                    it.copy(isLoading = false, errorBanner = err.message ?: "Workflow dispatch failed")
                }
            }
        }
    }

    fun rerunWorkflow(runId: Long) {
        val repo = stagingRepository.activeRepo.value ?: return
        viewModelScope.launch {
            val res = gitHubRepository.rerunWorkflow(repo.owner, repo.name, runId)
            res.onSuccess {
                internalState.update { it.copy(statusBanner = "Re-run requested.") }
                refreshActions()
            }.onFailure { err ->
                internalState.update { it.copy(errorBanner = err.message ?: "Re-run failed") }
            }
        }
    }

    fun cancelWorkflowRun(runId: Long) {
        val repo = stagingRepository.activeRepo.value ?: return
        viewModelScope.launch {
            val res = gitHubRepository.cancelWorkflowRun(repo.owner, repo.name, runId)
            res.onSuccess {
                internalState.update { it.copy(statusBanner = "Cancellation requested.") }
                refreshActions()
            }.onFailure { err ->
                internalState.update { it.copy(errorBanner = err.message ?: "Cancel failed") }
            }
        }
    }

    fun loadRunDetails(runId: Long) {
        val repo = stagingRepository.activeRepo.value ?: return
        viewModelScope.launch {
            val jobsRes = gitHubRepository.getRunJobs(repo.owner, repo.name, runId)
            val artifactsRes = gitHubRepository.getRunArtifacts(repo.owner, repo.name, runId)
            internalState.update {
                it.copy(
                    selectedRunId = runId,
                    selectedRunJobs = jobsRes.getOrDefault(emptyList()),
                    selectedRunArtifacts = artifactsRes.getOrDefault(emptyList())
                )
            }
        }
    }

    fun toggleAutoPoll(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setAutoPollActions(enabled)
            if (enabled) {
                maybeStartRunPolling(internalState.value.runs)
            } else {
                pollJob?.cancel()
            }
        }
    }

    private fun maybeStartRunPolling(runs: List<GitHubWorkflowRun>) {
        if (!uiState.value.autoPollActions || runs.none { it.isActive }) {
            pollJob?.cancel()
            return
        }
        if (pollJob?.isActive == true) return

        pollJob = viewModelScope.launch {
            while (uiState.value.autoPollActions) {
                delay(10_000)
                val repo = stagingRepository.activeRepo.value ?: break
                val latestRuns = gitHubRepository.listWorkflowRuns(repo.owner, repo.name).getOrNull() ?: continue
                internalState.update { it.copy(runs = latestRuns) }
                internalState.value.selectedRunId?.let { runId ->
                    val jobs = gitHubRepository.getRunJobs(repo.owner, repo.name, runId).getOrNull()
                    val artifacts = gitHubRepository.getRunArtifacts(repo.owner, repo.name, runId).getOrNull()
                    internalState.update {
                        it.copy(
                            selectedRunJobs = jobs ?: it.selectedRunJobs,
                            selectedRunArtifacts = artifacts ?: it.selectedRunArtifacts
                        )
                    }
                }
                if (latestRuns.none { it.isActive }) {
                    break
                }
            }
        }
    }

    private data class Quad<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )
}
