package com.pocketforge.app.domain.model

data class GitHubUser(
    val login: String,
    val name: String?,
    val avatarUrl: String?,
    val htmlUrl: String?
)

data class GitHubRepo(
    val id: Long,
    val fullName: String,
    val owner: String,
    val name: String,
    val description: String?,
    val defaultBranch: String,
    val isPrivate: Boolean,
    val language: String?,
    val updatedAt: String,
    val htmlUrl: String
)

data class GitHubBranch(
    val name: String,
    val commitSha: String,
    val isProtected: Boolean
)

data class RepoTreeItem(
    val path: String,
    val name: String,
    val type: String, // "blob" or "tree"
    val sha: String,
    val size: Long
) {
    val isBlob: Boolean get() = type == "blob"
}

data class RepoFileContent(
    val path: String,
    val branch: String,
    val sha: String,
    val content: String,
    val size: Long,
    val htmlUrl: String?
)

data class StagedFileChange(
    val path: String,
    val baseBranch: String,
    val baseSha: String?,
    val originalContent: String,
    val updatedContent: String,
    val changeType: FileChangeStatus,
    val updatedAt: Long
)

data class GitHubPullRequestSummary(
    val number: Int,
    val title: String,
    val state: String,
    val headRef: String,
    val baseRef: String,
    val authorLogin: String?,
    val htmlUrl: String,
    val updatedAt: String
)

data class GitHubPullRequestResult(
    val number: Int,
    val title: String,
    val htmlUrl: String,
    val headBranch: String,
    val baseBranch: String
)

data class GitHubCommitResult(
    val commitSha: String,
    val branch: String,
    val filesCommitted: Int,
    val htmlUrl: String?
)

data class GitHubWorkflow(
    val id: Long,
    val name: String,
    val path: String,
    val state: String,
    val htmlUrl: String
)

data class GitHubWorkflowRun(
    val id: Long,
    val name: String,
    val displayTitle: String,
    val workflowId: Long,
    val status: String,
    val conclusion: String?,
    val headBranch: String?,
    val headSha: String,
    val event: String,
    val actorLogin: String?,
    val createdAt: String,
    val updatedAt: String,
    val htmlUrl: String,
    val runNumber: Int
) {
    val isActive: Boolean
        get() = status.equals("queued", ignoreCase = true) ||
            status.equals("in_progress", ignoreCase = true) ||
            status.equals("waiting", ignoreCase = true)
}

data class GitHubJobStep(
    val number: Int,
    val name: String,
    val status: String,
    val conclusion: String?
)

data class GitHubWorkflowJob(
    val id: Long,
    val name: String,
    val status: String,
    val conclusion: String?,
    val steps: List<GitHubJobStep>
)

data class GitHubArtifact(
    val id: Long,
    val name: String,
    val sizeInBytes: Long,
    val expired: Boolean,
    val archiveDownloadUrl: String
)
