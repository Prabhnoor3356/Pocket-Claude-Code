package com.pocketforge.app.data.remote.github

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface GitHubApiService {

    @GET("user")
    suspend fun getAuthenticatedUser(): GitHubUserDto

    @GET("user/repos")
    suspend fun listRepositories(
        @Query("sort") sort: String = "updated",
        @Query("per_page") perPage: Int = 60,
        @Query("affiliation") affiliation: String = "owner,collaborator,organization_member"
    ): List<GitHubRepoDto>

    @GET("repos/{owner}/{repo}/branches")
    suspend fun listBranches(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 50
    ): List<GitHubBranchDto>

    @GET("repos/{owner}/{repo}/git/trees/{treeSha}")
    suspend fun getRepositoryTree(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path(value = "treeSha", encoded = true) treeSha: String,
        @Query("recursive") recursive: Int = 1
    ): GitHubTreeResponseDto

    @GET("repos/{owner}/{repo}/contents/{path}")
    suspend fun getFileContent(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path(value = "path", encoded = true) path: String,
        @Query("ref") ref: String
    ): GitHubFileContentDto

    @GET("repos/{owner}/{repo}/compare/{basehead}")
    suspend fun compareBranches(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path(value = "basehead", encoded = true) baseHead: String
    ): GitHubCompareResponseDto

    @GET("repos/{owner}/{repo}/pulls")
    suspend fun listPullRequests(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("state") state: String = "open",
        @Query("per_page") perPage: Int = 30
    ): List<GitHubPullRequestDto>

    @GET("repos/{owner}/{repo}/pulls/{pullNumber}/files")
    suspend fun listPullRequestFiles(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("pullNumber") pullNumber: Int,
        @Query("per_page") perPage: Int = 60
    ): List<GitHubCompareFileDto>

    @POST("repos/{owner}/{repo}/pulls")
    suspend fun createPullRequest(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: CreatePullRequestBodyDto
    ): GitHubPullRequestDto

    // --- Git Data API (atomic multi-file commit & branch creation) ---

    @GET("repos/{owner}/{repo}/git/ref/heads/{branch}")
    suspend fun getBranchRef(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path(value = "branch", encoded = true) branch: String
    ): GitRefResponseDto

    @POST("repos/{owner}/{repo}/git/refs")
    suspend fun createGitRef(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: CreateGitRefRequestDto
    ): GitRefResponseDto

    @GET("repos/{owner}/{repo}/git/commits/{commitSha}")
    suspend fun getGitCommit(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("commitSha") commitSha: String
    ): GitCommitDetailsDto

    @POST("repos/{owner}/{repo}/git/blobs")
    suspend fun createBlob(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: CreateBlobRequestDto
    ): CreateBlobResponseDto

    @POST("repos/{owner}/{repo}/git/trees")
    suspend fun createGitTree(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: CreateGitTreeRequestDto
    ): CreateGitTreeResponseDto

    @POST("repos/{owner}/{repo}/git/commits")
    suspend fun createGitCommit(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: CreateGitCommitRequestDto
    ): CreateGitCommitResponseDto

    @PATCH("repos/{owner}/{repo}/git/refs/heads/{branch}")
    suspend fun updateBranchRef(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path(value = "branch", encoded = true) branch: String,
        @Body body: UpdateGitRefRequestDto
    ): GitRefResponseDto

    // --- GitHub Actions API ---

    @GET("repos/{owner}/{repo}/actions/workflows")
    suspend fun listWorkflows(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 40
    ): GitHubWorkflowsResponseDto

    @GET("repos/{owner}/{repo}/actions/runs")
    suspend fun listWorkflowRuns(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 25
    ): GitHubWorkflowRunsResponseDto

    @GET("repos/{owner}/{repo}/actions/runs/{runId}/jobs")
    suspend fun listWorkflowRunJobs(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("runId") runId: Long
    ): GitHubWorkflowJobsResponseDto

    @GET("repos/{owner}/{repo}/actions/runs/{runId}/artifacts")
    suspend fun listWorkflowRunArtifacts(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("runId") runId: Long
    ): GitHubArtifactsResponseDto

    @POST("repos/{owner}/{repo}/actions/workflows/{workflowId}/dispatches")
    suspend fun dispatchWorkflow(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("workflowId") workflowId: Long,
        @Body body: WorkflowDispatchRequestDto
    ): Response<Unit>

    @POST("repos/{owner}/{repo}/actions/runs/{runId}/rerun")
    suspend fun rerunWorkflow(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("runId") runId: Long
    ): Response<Unit>

    @POST("repos/{owner}/{repo}/actions/runs/{runId}/cancel")
    suspend fun cancelWorkflowRun(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("runId") runId: Long
    ): Response<Unit>
}
