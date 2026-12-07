package com.pocketforge.app.data.remote.github

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GitHubUserDto(
    val login: String,
    val name: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("html_url") val htmlUrl: String? = null
)

@Serializable
data class GitHubOwnerDto(
    val login: String
)

@Serializable
data class GitHubRepoDto(
    val id: Long,
    @SerialName("full_name") val fullName: String,
    val owner: GitHubOwnerDto,
    val name: String,
    val description: String? = null,
    @SerialName("default_branch") val defaultBranch: String = "main",
    @SerialName("private") val isPrivate: Boolean = false,
    val language: String? = null,
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("html_url") val htmlUrl: String = ""
)

@Serializable
data class GitHubBranchCommitDto(
    val sha: String
)

@Serializable
data class GitHubBranchDto(
    val name: String,
    val commit: GitHubBranchCommitDto,
    @SerialName("protected") val isProtected: Boolean = false
)

@Serializable
data class GitHubTreeEntryDto(
    val path: String,
    val type: String,
    val sha: String,
    val size: Long? = null
)

@Serializable
data class GitHubTreeResponseDto(
    val sha: String,
    val truncated: Boolean = false,
    val tree: List<GitHubTreeEntryDto> = emptyList()
)

@Serializable
data class GitHubFileContentDto(
    val name: String = "",
    val path: String = "",
    val sha: String = "",
    val size: Long = 0L,
    val content: String? = null,
    val encoding: String? = null,
    @SerialName("html_url") val htmlUrl: String? = null
)

@Serializable
data class GitHubCompareFileDto(
    val filename: String,
    @SerialName("previous_filename") val previousFilename: String? = null,
    val status: String = "modified",
    val additions: Int = 0,
    val deletions: Int = 0,
    val patch: String? = null
)

@Serializable
data class GitHubCompareResponseDto(
    val status: String = "",
    @SerialName("ahead_by") val aheadBy: Int = 0,
    @SerialName("behind_by") val behindBy: Int = 0,
    val files: List<GitHubCompareFileDto> = emptyList()
)

@Serializable
data class GitHubPullBranchRefDto(
    val ref: String
)

@Serializable
data class GitHubPullRequestDto(
    val number: Int,
    val title: String,
    val state: String = "open",
    val head: GitHubPullBranchRefDto,
    val base: GitHubPullBranchRefDto,
    val user: GitHubOwnerDto? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class CreatePullRequestBodyDto(
    val title: String,
    val body: String,
    val head: String,
    val base: String
)

// --- Git Data API DTOs (multi-file atomic commit + branch creation) ---

@Serializable
data class GitRefObjectDto(
    val sha: String,
    val type: String = "commit"
)

@Serializable
data class GitRefResponseDto(
    val ref: String,
    @SerialName("object") val refObject: GitRefObjectDto
)

@Serializable
data class CreateGitRefRequestDto(
    val ref: String,
    val sha: String
)

@Serializable
data class CreateBlobRequestDto(
    val content: String,
    val encoding: String = "utf-8"
)

@Serializable
data class CreateBlobResponseDto(
    val sha: String
)

@Serializable
data class GitCommitTreeRefDto(
    val sha: String
)

@Serializable
data class GitCommitDetailsDto(
    val sha: String,
    val tree: GitCommitTreeRefDto
)

@Serializable
data class GitTreeNodeInputDto(
    val path: String,
    val mode: String = "100644",
    val type: String = "blob",
    val sha: String? = null
)

@Serializable
data class CreateGitTreeRequestDto(
    @SerialName("base_tree") val baseTree: String,
    val tree: List<GitTreeNodeInputDto>
)

@Serializable
data class CreateGitTreeResponseDto(
    val sha: String
)

@Serializable
data class CreateGitCommitRequestDto(
    val message: String,
    val tree: String,
    val parents: List<String>
)

@Serializable
data class CreateGitCommitResponseDto(
    val sha: String,
    @SerialName("html_url") val htmlUrl: String? = null
)

@Serializable
data class UpdateGitRefRequestDto(
    val sha: String,
    val force: Boolean = false
)

// --- GitHub Actions DTOs ---

@Serializable
data class GitHubWorkflowDto(
    val id: Long,
    val name: String,
    val path: String,
    val state: String,
    @SerialName("html_url") val htmlUrl: String = ""
)

@Serializable
data class GitHubWorkflowsResponseDto(
    val workflows: List<GitHubWorkflowDto> = emptyList()
)

@Serializable
data class GitHubWorkflowRunDto(
    val id: Long,
    val name: String? = null,
    @SerialName("display_title") val displayTitle: String? = null,
    @SerialName("workflow_id") val workflowId: Long = 0L,
    val status: String = "queued",
    val conclusion: String? = null,
    @SerialName("head_branch") val headBranch: String? = null,
    @SerialName("head_sha") val headSha: String = "",
    val event: String = "",
    val actor: GitHubOwnerDto? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("run_number") val runNumber: Int = 0
)

@Serializable
data class GitHubWorkflowRunsResponseDto(
    @SerialName("workflow_runs") val workflowRuns: List<GitHubWorkflowRunDto> = emptyList()
)

@Serializable
data class GitHubJobStepDto(
    val number: Int,
    val name: String,
    val status: String = "",
    val conclusion: String? = null
)

@Serializable
data class GitHubWorkflowJobDto(
    val id: Long,
    val name: String,
    val status: String = "",
    val conclusion: String? = null,
    val steps: List<GitHubJobStepDto> = emptyList()
)

@Serializable
data class GitHubWorkflowJobsResponseDto(
    val jobs: List<GitHubWorkflowJobDto> = emptyList()
)

@Serializable
data class GitHubArtifactDto(
    val id: Long,
    val name: String,
    @SerialName("size_in_bytes") val sizeInBytes: Long = 0L,
    val expired: Boolean = false,
    @SerialName("archive_download_url") val archiveDownloadUrl: String = ""
)

@Serializable
data class GitHubArtifactsResponseDto(
    val artifacts: List<GitHubArtifactDto> = emptyList()
)

@Serializable
data class WorkflowDispatchRequestDto(
    val ref: String,
    val inputs: Map<String, String> = emptyMap()
)
