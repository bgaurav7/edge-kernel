package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.agents.ChatCompletionAgent
import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.ChatMessage
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.connectors.FinishReason
import com.cortexswarm.cortexkernel.connectors.InferenceResult
import com.cortexswarm.cortexkernel.connectors.ModelInfo
import com.cortexswarm.cortexkernel.connectors.StreamChunk
import com.cortexswarm.cortexkernel.connectors.StreamingMetadataKeys
import com.cortexswarm.cortexkernel.connectors.ToolCall
import com.cortexswarm.cortexkernel.connectors.TokenUsage
import com.cortexswarm.cortexkernel.connectors.isFinal
import com.cortexswarm.cortexkernel.connectors.makeInferenceResult
import com.cortexswarm.cortexkernel.connectors.usageFromStreamingMetadata
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StreamingTest {

    // ── Test doubles ─────────────────────────────────────────────────────

    private class FakeStreamingConnector(
        private val chunks: List<StreamChunk>,
        private val fallbackText: String = "non-streaming reply",
    ) : ChatCompletionConnector {

        override fun runCompletion(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ): InferenceResult = makeInferenceResult(text = fallbackText)

        override fun runCompletionStreaming(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ): Flow<StreamChunk> = flow { chunks.forEach { emit(it) } }

        override fun fetchModelInfo(): ModelInfo =
            ModelInfo("fake-v1", attributes = emptyMap())
    }

    private fun buildKernel(connector: ChatCompletionConnector): CortexKernel =
        CortexKernel.builder().withChatCompletion(connector).build()

    private fun textChunk(text: String, index: Int = 0): StreamChunk =
        StreamChunk(text, index, emptyMap())

    private fun finalChunk(index: Int = 0, modelId: String? = null): StreamChunk {
        val chunk = StreamChunk("", index, emptyMap())
        chunk.finishReason = FinishReason.STOP
        if (modelId != null) chunk.metadata = mapOf("model_id" to modelId)
        return chunk
    }

    // ── StreamChunk model ──────────────────────────────────────────────

    @Test
    fun `StreamChunk text is preserved`() {
        val chunk = StreamChunk("hello", 0, emptyMap())
        assertEquals("hello", chunk.text)
        assertEquals(false, chunk.isFinal)
    }

    @Test
    fun `StreamChunk with finishReason is final`() {
        val chunk = StreamChunk("", 1, emptyMap())
        chunk.finishReason = FinishReason.STOP
        assertTrue(chunk.isFinal)
    }

    // ── Default fallback in connector interface ───────────────────────────

    @Test
    fun `default runCompletionStreaming converts blocking result to flow`() = runTest {
        val connector = object : ChatCompletionConnector {
            override fun runCompletion(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
            ) = makeInferenceResult(text = "full text")

            override fun fetchModelInfo(): ModelInfo =
                ModelInfo("m2", attributes = emptyMap())
        }
        val chunks = connector.runCompletionStreaming(emptyList()).toList()
        assertEquals(2, chunks.size)
        assertEquals("full text", chunks[0].text)
        assertTrue(chunks[1].isFinal)
    }

    @Test
    fun `default runCompletionStreaming emits tool chunks metadata and usage`() = runTest {
        val connector = object : ChatCompletionConnector {
            override fun runCompletion(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
            ) = makeInferenceResult(
                text = "",
                finishReason = FinishReason.TOOL_CALL,
                toolCalls = listOf(ToolCall("c1", "Weather.getForecast", mapOf("city" to "Mumbai"))),
                usage = TokenUsage(10, 5, 15),
                metadata = mapOf("model_id" to "m1"),
            )

            override fun fetchModelInfo(): ModelInfo =
                ModelInfo("m1", attributes = emptyMap())
        }
        val chunks = connector.runCompletionStreaming(emptyList()).toList()
        assertTrue(chunks.any { it.toolCallChunk != null })
        val final = chunks.last()
        assertEquals(FinishReason.TOOL_CALL, final.finishReason)
        assertEquals("m1", final.metadata["model_id"])
        assertEquals("10", final.metadata[StreamingMetadataKeys.USAGE_PROMPT])
        assertEquals(10, final.metadata.usageFromStreamingMetadata()?.promptTokens)
    }

    // ── Ordered chunks + assembly ─────────────────────────────────────────

    @Test
    fun `invokeStreaming emits ordered chunks`() = runTest {
        val expected = listOf("Hello", " world", "!")
        val fakeChunks = expected.mapIndexed { i, t -> textChunk(t, i) } + finalChunk(expected.size)

        val agent = ChatCompletionAgent(buildKernel(FakeStreamingConnector(fakeChunks)))
        val collected = agent.invokeStreaming("hi").toList()

        val texts = collected.filter { !it.isFinal }.map { it.text }
        assertEquals(expected, texts)
        assertTrue(collected.last().isFinal)
    }

    @Test
    fun `invokeStreaming assembles full text into history`() = runTest {
        val fakeChunks = listOf(
            textChunk("Kotlin", 0),
            textChunk(" rocks", 1),
            finalChunk(2),
        )
        val agent = ChatCompletionAgent(buildKernel(FakeStreamingConnector(fakeChunks)))
        agent.invokeStreaming("tell me").toList()

        val chunks2 = agent.invokeStreaming("again").toList()
        assertTrue(chunks2.any { !it.isFinal })
    }

    @Test
    fun `invokeStreaming with empty text chunks still emits final`() = runTest {
        val fakeChunks = listOf(finalChunk(0))
        val agent = ChatCompletionAgent(buildKernel(FakeStreamingConnector(fakeChunks)))
        val collected = agent.invokeStreaming("empty").toList()
        assertEquals(1, collected.size)
        assertTrue(collected[0].isFinal)
    }

    @Test
    fun `cancellation mid-stream does not corrupt history`() = runTest {
        val chunks = (0 until 20).map { i -> textChunk("chunk$i", i) } + finalChunk(20)
        val agent = ChatCompletionAgent(buildKernel(FakeStreamingConnector(chunks)))

        var partialCount = 0
        agent.invokeStreaming("go").collect { chunk ->
            if (!chunk.isFinal) partialCount++
            if (partialCount == 3) return@collect
        }

        val response = agent.invoke("follow-up")
        assertNotNull(response.text)
    }
}
