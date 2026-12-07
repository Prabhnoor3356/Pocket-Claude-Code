package com.pocketforge.app.data.repository

import com.pocketforge.app.data.remote.github.CreateBlobRequestDto
import com.pocketforge.app.data.remote.github.CreateGitCommitRequestDto
import com.pocketforge.app.data.remote.github.CreateGitRefRequestDto
import com.pocketforge.app.data.remote.github.CreateGitTreeRequestDto
import com.pocketforge.app.data.remote.github.CreatePullRequestBodyDto
import com.pocketforge.app.data.remote.github.GitHubApiService
import com.pocketforge.app.data.remote.github.GitTreeNodeInputDto
import com.pocketforge.app.data.remote.github.UpdateGitRefRequestDto
import com.pocketforge.app.data.remote.github.WorkflowDispatchRequestDto
import com.pocketforge.app.domain.model.FileChangeStatus
import com.pocketforge.app.domain.model.GitHubArtifact
import com.pocketforge.app.domain.model.GitHubBranch
import com.pocketforge.app.domain.model.GitHubCommitResult
import com.pocketforge.app.domain.model.GitHubPullRequestResult
import com.pocketforge.app.domain.model.GitHubPullRequestSummary
import com.pocketforge.app.domain.model.GitHubRepo
import com.pocketforge.app.domain.model.GitHubUser
import com.pocketforge.app.domain.model.GitHubWorkflow
import com.pocketforge.app.domain.model.GitHubWorkflowJob
import com.pocketforge.app.domain.model.GitHubWorkflowRun
import com.pocketforge.app.domain.model.GitHubJobStep
import com.pocketforge.app.domain.model.ParsedDiffFile
import com.pocketforge.app.domain.model.RepoFileContent
import com.pocketforge.app.domain.model.RepoTreeItem
import com.pocketforge.app.domain.model.StagedFileChange
import com.pocketforge.app.domain.parser.DiffAndCodeParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Base64

class GitHubRepository(
    private val api: GitHubApiService
) {

    suspend fun getAuthenticatedUser(): Result<GitHubUser> = safeCall {
        val dto = api.getAuthenticatedUser()
        GitHubUser(
            login = dto.login,
            name = dto.name,
            avatarUrl = dto.avatarUrl,
            htmlUrl = dto.htmlUrl
        )
    }

    suspend fun listRepositories(): Result<List<GitHubRepo>> = safeCall {
        api.listRepositories().map { dto ->
            GitHubRepo(
                id = dto.id,
                fullName = dto.fullName,
                owner = dto.owner.login,
                name = dto.name,
                description = dto.description,
                defaultBranch = dto.defaultBranch,
                isPrivate = dto.isPrivate,
                language = dto.language,
                updatedAt = dto.updatedAt,
                htmlUrl = dto.htmlUrl
            )
        }
    }

    suspend fun listBranches(owner: String, repo: String): Result<List<GitHubBranch>> = safeCall {
        api.listBranches(owner, repo).map { dto ->
            GitHubBranch(
                name = dto.name,
                commitSha = dto.commit.sha,
                isProtected = dto.isProtected
            )
        }
    }

    suspend fun getRepositoryTree(
        owner: String,
        repo: String,
        branch: String
    ): Result<List<RepoTreeItem>> = safeCall {
        val encodedBranch = encodePathSegments(branch)
        val resp = api.getRepositoryTree(owner, repo, encodedBranch, recursive = 1)
        resp.tree
            .filter { it.type == "blob" }
            .sortedBy { it.path.lowercase() }
            .map { entry ->
                RepoTreeItem(
                    path = entry.path,
                    name = entry.path.substringAfterLast('/'),
                    type = entry.type,
                    sha = entry.sha,
                    size = entry.size ?: 0L
                )
            }
    }

    suspend fun getFileContent(
        owner: String,
        repo: String,
        path: String,
        branch: String
    ): Result<RepoFileContent> = safeCall {
        val encodedPath = encodePathSegments(path)
        val dto = api.getFileContent(owner, repo, encodedPath, branch)
        val decoded = decodeGitHubBase64(dto.content.orEmpty())
        RepoFileContent(
            path = dto.path.ifBlank { path },
            branch = branch,
            sha = dto.sha,
            content = decoded,
            size = dto.size,
            htmlUrl = dto.htmlUrl
        )
    }

    suspend fun listPullRequests(
        owner: String,
        repo: String
    ): Result<List<GitHubPullRequestSummary>> = safeCall {
        api.listPullRequests(owner, repo).map { dto ->
            GitHubPullRequestSummary(
                number = dto.number,
                title = dto.title,
                state = dto.state,
                headRef = dto.head.ref,
                baseRef = dto.base.ref,
                authorLogin = dto.user?.login,
                htmlUrl = dto.htmlUrl,
                updatedAt = dto.updatedAt
            )
        }
    }

    suspend fun getPullRequestDiffs(
        owner: String,
        repo: String,
        pullNumber: Int
    ): Result<List<ParsedDiffFile>> = safeCall {
        val files = api.listPullRequestFiles(owner, repo, pullNumber)
        files.flatMap { fileDto ->
            val patch = fileDto.patch.orEmpty()
            if (patch.isBlank()) {
                emptyList()
            } else {
                val syntheticHeader = buildString {
                    appendLine("--- a/${fileDto.previousFilename ?: fileDto.filename}")
                    appendLine("+++ b/${fileDto.filename}")
                    append(patch)
                }
                DiffAndCodeParser.parseUnifiedDiff(
                    rawPatch = syntheticHeader,
                    fallbackPath = fileDto.filename,
                    idPrefix = "pr_$pullNumber"
                )
            }
        }
    }

    suspend fun compareBranchesDiffs(
        owner: String,
        repo: String,
        baseBranch: String,
        headBranch: String
    ): Result<List<ParsedDiffFile>> = safeCall {
        val baseHead = "${encodePathSegments(baseBranch)}...${encodePathSegments(headBranch)}"
        val resp = api.compareBranches(owner, repo, baseHead)
        resp.files.flatMap { fileDto ->
            val patch = fileDto.patch.orEmpty()
            if (patch.isBlank()) {
                emptyList()
            } else {
                val syntheticHeader = buildString {
                    appendLine("--- a/${fileDto.previousFilename ?: fileDto.filename}")
                    appendLine("+++ b/${fileDto.filename}")
                    append(patch)
                }
                DiffAndCodeParser.parseUnifiedDiff(
                    rawPatch = syntheticHeader,
                    fallbackPath = fileDto.filename,
                    idPrefix = "cmp"
                )
            }
        }
    }

    suspend fun commitStagedChanges(
        owner: String,
        repo: String,
        baseBranch: String,
        targetBranch: String,
        createNewBranch: Boolean,
        commitMessage: String,
        stagedChanges: List<StagedFileChange>
    ): Result<GitHubCommitResult> = safeCall {
        require(stagedChanges.isNotEmpty()) { "No staged changes to commit." }
        require(commitMessage.isNotBlank()) { "Commit message cannot be empty." }

        val encodedBase = encodePathSegments(baseBranch)
        val encodedTarget = encodePathSegments(targetBranch)

        val headSha: String = if (createNewBranch && targetBranch != baseBranch) {
            val baseRef = api.getBranchRef(owner, repo, encodedBase)
            val created = api.createGitRef(
                owner = owner,
                repo = repo,
                body = CreateGitRefRequestDto(
                    ref = "refs/heads/$targetBranch",
                    sha = baseRef.refObject.sha
                )
            )
            created.refObject.sha
        } else {
            api.getBranchRef(owner, repo, encodedTarget).refObject.sha
        }

        val headCommit = api.getGitCommit(owner, repo, headSha)
        val treeInputs = stagedChanges.map { change ->
            if (change.changeType == FileChangeStatus.DELETED) {
                GitTreeNodeInputDto(
                    path = change.path,
                    mode = "100644",
                    type = "blob",
                    sha = null
                )
            } else {
                val blob = api.createBlob(
                    owner = owner,
                    repo = repo,
                    body = CreateBlobRequestDto(
                        content = change.updatedContent,
                        encoding = "utf-8"
                    )
                )
                GitTreeNodeInputDto(
                    path = change.path,
                    mode = "100644",
                    type = "blob",
                    sha = blob.sha
                )
            }
        }

        val newTree = api.createGitTree(
            owner = owner,
            repo = repo,
            body = CreateGitTreeRequestDto(
                baseTree = headCommit.tree.sha,
                tree = treeInputs
            )
        )

        val newCommit = api.createGitCommit(
            owner = owner,
            repo = repo,
            body = CreateGitCommitRequestDto(
                message = commitMessage.trim(),
                tree = newTree.sha,
                parents = listOf(headSha)
            )
        )

        api.updateBranchRef(
            owner = owner,
            repo = repo,
            branch = encodedTarget,
            body = UpdateGitRefRequestDto(sha = newCommit.sha, force = false)
        )

        GitHubCommitResult(
            commitSha = newCommit.sha,
            branch = targetBranch,
            filesCommitted = stagedChanges.size,
            htmlUrl = newCommit.htmlUrl
        )
    }

    suspend fun createPullRequest(
        owner: String,
        repo: String,
        title: String,
        body: String,
        headBranch: String,
        baseBranch: String
    ): Result<GitHubPullRequestResult> = safeCall {
        val pr = api.createPullRequest(
            owner = owner,
            repo = repo,
            body = CreatePullRequestBodyDto(
                title = title.trim(),
                body = body.trim(),
                head = headBranch.trim(),
                base = baseBranch.trim()
            )
        )
        GitHubPullRequestResult(
            number = pr.number,
            title = pr.title,
            htmlUrl = pr.htmlUrl,
            headBranch = pr.head.ref,
            baseBranch = pr.base.ref
        )
    }

    suspend fun listWorkflows(owner: String, repo: String): Result<List<GitHubWorkflow>> = safeCall {
        api.listWorkflows(owner, repo).workflows.map { dto ->
            GitHubWorkflow(
                id = dto.id,
                name = dto.name,
                path = dto.path,
                state = dto.state,
                htmlUrl = dto.htmlUrl
            )
        }
    }

    suspend fun listWorkflowRuns(owner: String, repo: String): Result<List<GitHubWorkflowRun>> = safeCall {
        api.listWorkflowRuns(owner, repo).workflowRuns.map { dto ->
            GitHubWorkflowRun(
                id = dto.id,
                name = dto.name ?: "Workflow",
                displayTitle = dto.displayTitle ?: dto.name ?: "Run #${dto.runNumber}",
                workflowId = dto.workflowId,
                status = dto.status,
                conclusion = dto.conclusion,
                headBranch = dto.headBranch,
                headSha = dto.headSha,
                event = dto.event,
                actorLogin = dto.actor?.login,
                createdAt = dto.createdAt,
                updatedAt = dto.updatedAt,
                htmlUrl = dto.htmlUrl,
                runNumber = dto.runNumber
            )
        }
    }

    suspend fun getRunJobs(owner: String, repo: String, runId: Long): Result<List<GitHubWorkflowJob>> = safeCall {
        api.listWorkflowRunJobs(owner, repo, runId).jobs.map { job ->
            GitHubWorkflowJob(
                id = job.id,
                name = job.name,
                status = job.status,
                conclusion = job.conclusion,
                steps = job.steps.map { step ->
                    GitHubJobStep(
                        number = step.number,
                        name = step.name,
                        status = step.status,
                        conclusion = step.conclusion
                    )
                }
            )
        }
    }

    suspend fun getRunArtifacts(owner: String, repo: String, runId: Long): Result<List<GitHubArtifact>> = safeCall {
        api.listWorkflowRunArtifacts(owner, repo, runId).artifacts.map { art ->
            GitHubArtifact(
                id = art.id,
                name = art.name,
                sizeInBytes = art.sizeInBytes,
                expired = art.expired,
                archiveDownloadUrl = art.archiveDownloadUrl
            )
        }
    }

    suspend fun dispatchWorkflow(
        owner: String,
        repo: String,
        workflowId: Long,
        ref: String,
        inputs: Map<String, String> = emptyMap()
    ): Result<Unit> = safeCall {
        val resp = api.dispatchWorkflow(
            owner = owner,
            repo = repo,
            workflowId = workflowId,
            body = WorkflowDispatchRequestDto(ref = ref, inputs = inputs)
        )
        if (!resp.isSuccessful) {
            throw HttpException(resp)
        }
    }

    suspend fun rerunWorkflow(owner: String, repo: String, runId: Long): Result<Unit> = safeCall {
        val resp = api.rerunWorkflow(owner, repo, runId)
        if (!resp.isSuccessful) {
            throw HttpException(resp)
        }
    }

    suspend fun cancelWorkflowRun(owner: String, repo: String, runId: Long): Result<Unit> = safeCall {
        val resp = api.cancelWorkflowRun(owner, repo, runId)
        if (!resp.isSuccessful) {
            throw HttpException(resp)
        }
    }

    private suspend fun <T> safeCall(block: suspend () -> T): Result<T> = withContext(Dispatchers.IO) {
        try {
            Result.success(block())
        } catch (e: HttpException) {
            val errBody = runCatching { e.response()?.errorBody()?.string() }.getOrNull()
            val message = when (e.code()) {
                401 -> "GitHub HTTP 401: Invalid or expired Personal Access Token."
                403 -> "GitHub HTTP 403: Access denied or rate limit reached. ${errBody.orEmpty().take(120)}"
                404 -> "GitHub HTTP 404: Resource not found or missing repo scope."
                422 -> "GitHub HTTP 422: Validation error. ${errBody.orEmpty().take(160)}"
                else -> "GitHub HTTP ${e.code()}: ${errBody.orEmpty().take(160)}"
            }
            Result.failure(IllegalStateException(message.trim(), e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        fun decodeGitHubBase64(raw: String): String {
            val cleaned = raw.replace("\n", "").replace("\r", "").trim()
            if (cleaned.isEmpty()) return ""
            val bytes = Base64.getMimeDecoder().decode(cleaned)
            return String(bytes, StandardCharsets.UTF_8)
        }

        fun encodePathSegments(path: String): String {
            return path.trimStart('/')
                .split('/')
                .joinToString("/") { segment ->
                    URLEncoder.encode(segment, StandardCharsets.UTF_8.name())
                        .replace("+", "%20")
                }
        }
    }
}
