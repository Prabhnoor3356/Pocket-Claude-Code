package com.pocketforge.app.data.remote.ai

import com.pocketforge.app.domain.model.AiProvider
import com.pocketforge.app.domain.model.ChatMessage
import com.pocketforge.app.domain.model.ChatRole
import com.pocketforge.app.domain.model.ModelProfile
import com.pocketforge.app.domain.model.StreamEvent
import com.pocketforge.app.domain.model.TaskProfileKind
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AiStreamingClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: AiStreamingClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = AiStreamingClient()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `streams OpenAI compatible reasoning and content deltas with usage`() = runTest {
        val ssePayload = buildString {
            append("data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"Thinking...\"}}]}\n\n")
            append("data: {\"choices\":[{\"delta\":{\"content\":\"Hello \"}}]}\n\n")
            append("data: {\"choices\":[{\"delta\":{\"content\":\"World\"}}]}\n\n")
            append("data: {\"choices\":[],\"usage\":{\"prompt_tokens\":12,\"completion_tokens\":8,\"total_tokens\":20}}\n\n")
            append("data: [DONE]\n\n")
        }

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "text/event-stream")
                .setBody(ssePayload)
        )

        val profile = ModelProfile(
            id = "p1",
            name = "DeepSeek",
            kind = TaskProfileKind.REASONING,
            provider = AiProvider.DEEPSEEK,
            modelId = "deepseek-reasoner",
            tagline = "Test",
            maxTokens = 1024,
            temperature = 0.2,
            inputCostPerMillionUsd = 0.5,
            outputCostPerMillionUsd = 2.0
        )

        val events = client.streamCompletion(
            profile = profile,
            apiKey = "test-key",
            customBaseUrl = server.url("/").toString(),
            systemPrompt = "You are concise.",
            history = listOf(ChatMessage("m1", "s1", ChatRole.USER, "Hi", createdAt = 1L))
        ).toList()

        val reasoning = events.filterIsInstance<StreamEvent.DeltaReasoning>().joinToString("") { it.text }
        val content = events.filterIsInstance<StreamEvent.DeltaText>().joinToString("") { it.text }
        val usage = events.filterIsInstance<StreamEvent.UsageReported>().single()

        assertEquals("Thinking...", reasoning)
        assertEquals("Hello World", content)
        assertEquals(12, usage.inputTokens)
        assertEquals(8, usage.outputTokens)
        assertTrue(events.any { it is StreamEvent.Completed })
    }

    @Test
    fun `streams Anthropic thinking and text events cleanly`() = runTest {
        val ssePayload = buildString {
            append("event: message_start\n")
            append("data: {\"type\":\"message_start\",\"message\":{\"usage\":{\"input_tokens\":25,\"output_tokens\":1}}}\n\n")
            append("event: content_block_delta\n")
            append("data: {\"type\":\"content_block_delta\",\"delta\":{\"type\":\"thinking_delta\",\"thinking\":\"Check diff\"}}\n\n")
            append("event: content_block_delta\n")
            append("data: {\"type\":\"content_block_delta\",\"delta\":{\"type\":\"text_delta\",\"text\":\"Patched!\"}}\n\n")
            append("event: message_delta\n")
            append("data: {\"type\":\"message_delta\",\"delta\":{\"stop_reason\":\"end_turn\"},\"usage\":{\"output_tokens\":9}}\n\n")
            append("event: message_stop\n")
            append("data: {\"type\":\"message_stop\"}\n\n")
        }

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "text/event-stream")
                .setBody(ssePayload)
        )

        val profile = ModelProfile(
            id = "p2",
            name = "Claude",
            kind = TaskProfileKind.REASONING,
            provider = AiProvider.ANTHROPIC,
            modelId = "claude-3-7-sonnet-latest",
            tagline = "Test",
            maxTokens = 2048,
            temperature = 1.0,
            inputCostPerMillionUsd = 3.0,
            outputCostPerMillionUsd = 15.0,
            thinkingBudgetTokens = 1024
        )

        val events = client.streamCompletion(
            profile = profile,
            apiKey = "sk-ant-test",
            customBaseUrl = server.url("/").toString(),
            systemPrompt = "System",
            history = listOf(ChatMessage("m1", "s1", ChatRole.USER, "Check", createdAt = 1L))
        ).toList()

        assertEquals("Check diff", events.filterIsInstance<StreamEvent.DeltaReasoning>().joinToString("") { it.text })
        assertEquals("Patched!", events.filterIsInstance<StreamEvent.DeltaText>().joinToString("") { it.text })
        val usage = events.filterIsInstance<StreamEvent.UsageReported>().last()
        assertEquals(25, usage.inputTokens)
        assertEquals(9, usage.outputTokens)
    }
}
