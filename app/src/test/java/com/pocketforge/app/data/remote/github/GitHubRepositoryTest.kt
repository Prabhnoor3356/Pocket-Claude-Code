package com.pocketforge.app.data.remote.github

import com.pocketforge.app.data.repository.GitHubRepository
import com.pocketforge.app.domain.model.FileChangeStatus
import com.pocketforge.app.domain.model.StagedFileChange
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.Base64

class GitHubRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var repository: GitHubRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val service = GitHubApiFactory.create(
            baseUrl = server.url("/").toString(),
            tokenProvider = { "ghp_mock_token" }
        )
        repository = GitHubRepository(service)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `decodes multiline GitHub Base64 file content`() = runTest {
        val sampleText = "package demo\n\nfun main() = println(\"PocketForge\")\n"
        val encoded = Base64.getMimeEncoder(64, "\n".toByteArray())
            .encodeToString(sampleText.toByteArray(StandardCharsets.UTF_8))
        val escapedJsonEncoded = encoded.replace("\n", "\\n")

        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "name": "Main.kt",
                  "path": "src/Main.kt",
                  "sha": "abc123",
                  "size": 48,
                  "content": "$escapedJsonEncoded",
                  "encoding": "base64"
                }
                """.trimIndent()
            )
        )

        val result = repository.getFileContent("owner", "repo", "src/Main.kt", "main")
        assertTrue(result.isSuccess)
        assertEquals(sampleText, result.getOrThrow().content)
        val recordedReq = server.takeRequest()
        assertEquals("Bearer ghp_mock_token", recordedReq.getHeader("Authorization"))
        assertTrue(recordedReq.path!!.startsWith("/repos/owner/repo/contents/src/Main.kt"))
    }

    @Test
    fun `executes atomic Git Data API commit flow across staged files`() = runTest {
        // 1. GET branch ref
        server.enqueue(MockResponse().setBody("""{"ref":"refs/heads/main","object":{"sha":"base_sha","type":"commit"}}"""))
        // 2. GET commit
        server.enqueue(MockResponse().setBody("""{"sha":"base_sha","tree":{"sha":"base_tree_sha"}}"""))
        // 3. POST blob
        server.enqueue(MockResponse().setBody("""{"sha":"new_blob_sha"}"""))
        // 4. POST tree
        server.enqueue(MockResponse().setBody("""{"sha":"new_tree_sha"}"""))
        // 5. POST commit
        server.enqueue(MockResponse().setBody("""{"sha":"new_commit_sha","html_url":"https://github.com/o/r/commit/new_commit_sha"}"""))
        // 6. PATCH branch ref
        server.enqueue(MockResponse().setBody("""{"ref":"refs/heads/main","object":{"sha":"new_commit_sha","type":"commit"}}"""))

        val staged = listOf(
            StagedFileChange(
                path = "README.md",
                baseBranch = "main",
                baseSha = "old",
                originalContent = "# Old",
                updatedContent = "# New",
                changeType = FileChangeStatus.MODIFIED,
                updatedAt = 1L
            )
        )

        val res = repository.commitStagedChanges(
            owner = "owner",
            repo = "repo",
            baseBranch = "main",
            targetBranch = "main",
            createNewBranch = false,
            commitMessage = "docs: update README",
            stagedChanges = staged
        )

        assertTrue(res.isSuccess)
        val commit = res.getOrThrow()
        assertEquals("new_commit_sha", commit.commitSha)
        assertEquals(1, commit.filesCommitted)
        assertEquals(6, server.requestCount)
    }

    @Test
    fun `dispatches workflow returning 204 No Content cleanly`() = runTest {
        server.enqueue(MockResponse().setResponseCode(204))
        val res = repository.dispatchWorkflow("owner", "repo", 42L, "main", mapOf("build_release" to "true"))
        assertTrue(res.isSuccess)
    }
}
