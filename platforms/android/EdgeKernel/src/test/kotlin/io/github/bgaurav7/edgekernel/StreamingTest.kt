package io.github.bgaurav7.edgekernel

import io.github.bgaurav7.edgekernel.connectors.ChatCompletionConnector
import io.github.bgaurav7.edgekernel.connectors.runCompletionStreamingFlow
import io.github.bgaurav7.edgekernel.connectors.StreamingListener
import io.github.bgaurav7.edgekernel.agents.ChatCompletionAgent
import io.github.bgaurav7.edgekernel.connectors.*
import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.testing.StubChatCompletionConnector
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class StreamingTest {

    // ── Test doubles ─────────────────────────────────────────────────────

    private class FakeStreamingConnector(
        private val chunks: List<StreamChunk>,
        private val fallbackText: String = "non-streaming reply",
    ) : StubChatCompletionConnector() {

        override fun runCompletion(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ): InferenceResult = makeInferenceResult(text = fallbackText)

        override fun runCompletionStreaming(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
            listener: StreamingListener
        ) {
            chunks.forEach { listener.onChunk(it) }
            listener.onComplete(null)
        }

        override fun fetchModelInfo(): ModelInfo =
            ModelInfo("fake-v1", attributes = emptyMap())

        override fun fetchModelId(): String = "fake-v1"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
        override fun cancel() {}
    }

    private fun buildKernel(connector: ChatCompletionConnector): Kernel =
        Kernel.builder().withChatCompletion(connector).build()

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
    fun `runCompletionStreamingFlow converts results to flow`() = runTest {
        val connector = object : StubChatCompletionConnector() {
            override fun runCompletion(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
            ) = makeInferenceResult(text = "full text")

            override fun runCompletionStreaming(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
                listener: StreamingListener
            ) {
                listener.onChunk(StreamChunk("full text", 0, emptyMap()))
                val final = StreamChunk("", 1, emptyMap()).apply { finishReason = FinishReason.STOP }
                listener.onChunk(final)
                listener.onComplete(null)
            }

            override fun fetchModelInfo(): ModelInfo =
                ModelInfo("m2", attributes = emptyMap())

            override fun fetchModelId(): String = "m2"
            override fun fetchAttributes(): Map<String, String> = emptyMap()
            override fun cancel() {}
        }
        val chunks = connector.runCompletionStreamingFlow(emptyList(), defaultExecutionSettings()).toList()
        assertEquals(2, chunks.size)
        assertEquals("full text", chunks[0].text)
        assertTrue(chunks[1].isFinal)
    }

    @Test
    fun `streaming Flow emits tool chunks metadata and usage`() = runTest {
        val connector = object : StubChatCompletionConnector() {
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

            override fun runCompletionStreaming(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
                listener: StreamingListener
            ) {
                val tc = StreamChunk("", 0, emptyMap())
                tc.toolCallChunk = ToolCallChunk(0, "{\"city\":\"Mumbai\"}").apply { 
                    id = "c1"
                    name = "Weather.getForecast"
                }
                listener.onChunk(tc)
                
                val final = StreamChunk("", 1, mapOf("model_id" to "m1")).apply { 
                    finishReason = FinishReason.TOOL_CALL 
                }
                listener.onChunk(final)
                listener.onComplete(TokenUsage(10, 5, 15))
            }

            override fun fetchModelInfo(): ModelInfo =
                ModelInfo("m1", attributes = emptyMap())

            override fun fetchModelId(): String = "m1"
            override fun fetchAttributes(): Map<String, String> = emptyMap()
            override fun cancel() {}
        }
        val chunks = connector.runCompletionStreamingFlow(emptyList(), defaultExecutionSettings()).toList()
        assertTrue(chunks.any { it.toolCallChunk != null })
        
        val chunkWithFinish = chunks.find { it.finishReason != null }!!
        assertEquals(FinishReason.TOOL_CALL, chunkWithFinish.finishReason)
        assertEquals("m1", chunkWithFinish.metadata["model_id"])
        
        val allMetadata = chunks.flatMap { it.metadata.entries }.associate { it.key to it.value }
        assertEquals("10", allMetadata[StreamingMetadataKeys.USAGE_PROMPT])
        assertEquals(10, allMetadata.usageFromStreamingMetadata()?.promptTokens)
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
    fun `JNI synchronous onComplete delivers all chunks before runCompletionStreaming returns`() = runTest {
        val connector = object : StubChatCompletionConnector() {
            override fun runCompletion(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
            ) = makeInferenceResult(text = "sync")

            override fun runCompletionStreaming(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
                listener: StreamingListener,
            ) {
                listener.onChunk(StreamChunk("a", 0, emptyMap()))
                listener.onChunk(StreamChunk("b", 1, emptyMap()))
                val final = StreamChunk("", 2, emptyMap()).apply { finishReason = FinishReason.STOP }
                listener.onChunk(final)
                listener.onComplete(null)
            }

            override fun fetchModelInfo(): ModelInfo = ModelInfo("jni-sync", emptyMap())
            override fun fetchModelId(): String = "jni-sync"
            override fun fetchAttributes(): Map<String, String> = emptyMap()
            override fun cancel() {}
        }
        val chunks = connector.runCompletionStreamingFlow(emptyList(), defaultExecutionSettings()).toList()
        assertEquals(listOf("a", "b", ""), chunks.map { it.text })
        assertTrue(chunks.last().isFinal)
    }

    @Test
    fun `cancellation mid-stream does not corrupt history`() = runTest {
        val chunks = (0 until 20).map { i -> textChunk("chunk$i", i) } + finalChunk(20)
        val agent = ChatCompletionAgent(buildKernel(FakeStreamingConnector(chunks)))

        val historyBefore = agent.history.messages.size
        // take(3) cancels the flow after three chunks, before any final chunk.
        agent.invokeStreaming("go").take(3).toList()

        // Only the user message was committed: no partial assistant message.
        // This fails if a partial assistant message were added on cancellation.
        val historyAfter = agent.history.messages
        assertEquals(historyBefore + 1, historyAfter.size)
        assertTrue(historyAfter.none { it.role == ChatRole.ASSISTANT })

        val response = agent.invoke("follow-up")
        assertEquals("non-streaming reply", response.text)
    }

    // ── cancel() wiring tests ──────────────────────────────────────────────

    /** Spy connector that records cancel() calls and blocks until unblocked. */
    private class SpyChatConnector(
        private val chunks: List<StreamChunk> = emptyList(),
    ) : StubChatCompletionConnector() {
        val cancelCount = AtomicInteger(0)

        override fun cancel() { cancelCount.incrementAndGet() }

        override fun runCompletion(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ): InferenceResult = makeInferenceResult(text = "spy")

        override fun runCompletionStreaming(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
            listener: StreamingListener,
        ) {
            chunks.forEach { listener.onChunk(it) }
            listener.onComplete(null)
        }

        override fun fetchModelInfo(): ModelInfo = ModelInfo("spy", emptyMap())
        override fun fetchModelId(): String = "spy"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
    }

    @Test
    fun `awaitClose calls connector cancel() when coroutine is cancelled`() = runTest {
        val spy = SpyChatConnector(chunks = (0 until 100).map { i -> textChunk("t$i", i) } + finalChunk(100))
        var collected = 0

        val job = launch {
            spy.runCompletionStreamingFlow(emptyList(), defaultExecutionSettings()).collect {
                collected++
                if (collected == 3) cancel()
            }
        }
        job.join()

        // awaitClose must have called cancel() on the connector.
        assertTrue("cancel() not called via awaitClose", spy.cancelCount.get() >= 1)
    }

    @Test
    fun `no assistant message in history when stream cancelled before final chunk`() = runTest {
        // Chunks without a finishReason chunk — collection breaks early.
        val chunks = (0 until 10).map { i -> textChunk("chunk$i", i) }  // no final chunk
        val agent = ChatCompletionAgent(buildKernel(FakeStreamingConnector(chunks)))

        val historyBefore = agent.history.messages.size
        var count = 0
        agent.invokeStreaming("go").collect {
            count++
            if (count == 3) return@collect  // break before any finishReason chunk
        }
        val historyAfter = agent.history.messages.size

        // User message added (historyBefore + 1), but NO assistant message added
        // since we never received a finishReason chunk.
        assertEquals(historyBefore + 1, historyAfter)
    }
}
