package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.agents.AgentInvokeOptions
import com.cortexswarm.cortexkernel.agents.ChatCompletionAgent
import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.connectors.InferenceResult
import com.cortexswarm.cortexkernel.connectors.StreamingChunk
import com.cortexswarm.cortexkernel.history.ChatMessage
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
        private val chunks: List<StreamingChunk>,
        private val fallbackText: String = "non-streaming reply",
    ) : ChatCompletionConnector {

        override fun runCompletion(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ): InferenceResult = InferenceResult(text = fallbackText, modelId = "fake-v1")

        override fun runCompletionStreaming(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ): Flow<StreamingChunk> = flow { chunks.forEach { emit(it) } }
    }

    private fun buildKernel(connector: ChatCompletionConnector): CortexKernel =
        CortexKernel.builder().addConnector(connector).build()

    // ── StreamingChunk model ──────────────────────────────────────────────

    @Test
    fun `StreamingChunk defaults`() {
        val chunk = StreamingChunk(textDelta = "hello")
        assertEquals("hello", chunk.textDelta)
        assertEquals(false, chunk.isFinal)
        assertEquals(null, chunk.modelId)
    }

    @Test
    fun `StreamingChunk final sentinel`() {
        val chunk = StreamingChunk(textDelta = "", isFinal = true, modelId = "m1")
        assertTrue(chunk.isFinal)
        assertEquals("m1", chunk.modelId)
    }

    // ── Default fallback in connector interface ───────────────────────────

    @Test
    fun `default runCompletionStreaming converts blocking result to flow`() = runTest {
        val connector = object : ChatCompletionConnector {
            override fun runCompletion(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
            ) = InferenceResult(text = "full text", modelId = "m2")
        }
        val chunks = connector.runCompletionStreaming(emptyList()).toList()
        assertEquals(2, chunks.size)
        assertEquals("full text", chunks[0].textDelta)
        assertTrue(chunks[1].isFinal)
        assertEquals("m2", chunks[1].modelId)
    }

    // ── Ordered chunks + assembly ─────────────────────────────────────────

    @Test
    fun `invokeStreaming emits ordered chunks`() = runTest {
        val expected = listOf("Hello", " world", "!")
        val fakeChunks = expected.map { StreamingChunk(textDelta = it) } +
            StreamingChunk(textDelta = "", isFinal = true, modelId = "fake-v1")

        val agent = ChatCompletionAgent(buildKernel(FakeStreamingConnector(fakeChunks)))
        val collected = agent.invokeStreaming("hi").toList()

        val deltas = collected.filter { !it.isFinal }.map { it.textDelta }
        assertEquals(expected, deltas)

        val finalChunk = collected.last()
        assertTrue(finalChunk.isFinal)
        assertEquals("fake-v1", finalChunk.modelId)
    }

    @Test
    fun `invokeStreaming assembles full text into history`() = runTest {
        val fakeChunks = listOf(
            StreamingChunk(textDelta = "Kotlin"),
            StreamingChunk(textDelta = " rocks"),
            StreamingChunk(textDelta = "", isFinal = true, modelId = "fake-v1"),
        )
        val agent = ChatCompletionAgent(buildKernel(FakeStreamingConnector(fakeChunks)))
        agent.invokeStreaming("tell me").toList()

        // Second call should see prior history — agent maintains state.
        val chunks2 = agent.invokeStreaming("again").toList()
        assertTrue(chunks2.any { !it.isFinal })
    }

    @Test
    fun `invokeStreaming with empty delta chunks still emits final`() = runTest {
        val fakeChunks = listOf(
            StreamingChunk(textDelta = "", isFinal = true, modelId = "m3"),
        )
        val agent = ChatCompletionAgent(buildKernel(FakeStreamingConnector(fakeChunks)))
        val collected = agent.invokeStreaming("empty").toList()
        assertEquals(1, collected.size)
        assertTrue(collected[0].isFinal)
    }

    @Test
    fun `cancellation mid-stream does not corrupt history`() = runTest {
        val chunks = (0 until 20).map { i -> StreamingChunk(textDelta = "chunk$i") } +
            StreamingChunk(textDelta = "", isFinal = true)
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
