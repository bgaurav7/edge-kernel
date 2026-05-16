package com.cortexswarm.cortexkernel.demo.data

import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.connectors.InferenceResult
import com.cortexswarm.cortexkernel.connectors.StreamingChunk
import com.cortexswarm.cortexkernel.connectors.ToolCall
import com.cortexswarm.cortexkernel.demo.data.connector.StubConnector
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepositoryImpl
import com.cortexswarm.cortexkernel.demo.domain.models.MessageRole
import com.cortexswarm.cortexkernel.history.AuthorRole
import com.cortexswarm.cortexkernel.history.ChatMessage
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.plugins.FunctionResult
import com.cortexswarm.cortexkernel.plugins.KernelParameterMetadata
import com.cortexswarm.cortexkernel.plugins.Plugin
import com.cortexswarm.cortexkernel.plugins.kernelFunction
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [ChatRepositoryImpl] covering the scenarios from the review findings.
 *
 * [ChatRepositoryImpl] requires a [StubConnector] for metadata (connector name, model ID)
 * but inference goes through the kernel's registered connector. Tests use a fast in-memory
 * echo connector in the kernel so tests don't sleep 700 ms per call (StubConnector default).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatRepositoryImplTest {

    // ── Helpers ───────────────────────────────────────────────────────────

    /** Fast deterministic connector — no Thread.sleep. */
    private class FastConnector : ChatCompletionConnector {
        var callCount = 0
        override fun runCompletion(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ): InferenceResult {
            callCount++
            val last = messages.lastOrNull { it.role == com.cortexswarm.cortexkernel.history.AuthorRole.User }?.content ?: ""
            return InferenceResult(text = "Echo: $last", modelId = "fast-v1")
        }
        override fun runCompletionStreaming(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ): Flow<StreamingChunk> = flow {
            emit(StreamingChunk(textDelta = "streaming"))
            emit(StreamingChunk(textDelta = "", isFinal = true, modelId = "fast-v1"))
        }
    }

    /**
     * Build a repo wired with [FastConnector] for inference and [StubConnector] for metadata.
     * Pass a [connectorOverride] to replace the kernel connector (for error-path tests).
     */
    private fun buildRepo(
        connectorOverride: ChatCompletionConnector? = null,
    ): ChatRepositoryImpl {
        val inferenceConnector = connectorOverride ?: FastConnector()
        val kernel = CortexKernel.builder().addConnector(inferenceConnector).build()
        return ChatRepositoryImpl(kernel, StubConnector())
    }

    private fun buildRepoWithPlugin(): ChatRepositoryImpl {
        val kernel = CortexKernel.builder()
            .addConnector(FastConnector())
            .addPlugin(echoPlugin())
            .build()
        return ChatRepositoryImpl(kernel, StubConnector())
    }

    private fun echoPlugin() = Plugin.builder("Echo", "Echoes text")
        .addFunction(kernelFunction("echo") { args ->
            FunctionResult.Success(args["text"] ?: "")
        })
        .build()

    // ── Initial state ─────────────────────────────────────────────────────

    @Test
    fun `initial state — no messages, not loading, no error`() {
        val repo = buildRepo()
        assertTrue(repo.messages.value.isEmpty())
        assertFalse(repo.isLoading.value)
        assertNull(repo.error.value)
    }

    @Test
    fun `initial diagnostics is null`() {
        val repo = buildRepo()
        assertNull(repo.latestDiagnostics.value)
    }

    // ── Blocking invocation ───────────────────────────────────────────────

    @Test
    fun `sendMessage blocking — appends user and assistant messages`() = runTest {
        val repo = buildRepo()
        repo.setStreamingEnabled(false)

        repo.sendMessage("Hello")

        val msgs = repo.messages.value
        assertEquals(2, msgs.size)
        assertEquals(MessageRole.User, msgs[0].role)
        assertEquals(MessageRole.Assistant, msgs[1].role)
    }

    @Test
    fun `sendMessage blocking — loading resets to false after completion`() = runTest {
        val repo = buildRepo()
        repo.setStreamingEnabled(false)

        repo.sendMessage("Hello")

        assertFalse(repo.isLoading.value)
    }

    @Test
    fun `sendMessage empty string — no messages appended, no load`() = runTest {
        val repo = buildRepo()
        repo.sendMessage("   ")
        assertTrue(repo.messages.value.isEmpty())
        assertFalse(repo.isLoading.value)
    }

    @Test
    fun `sendMessage whitespace-only — ignored, no state change`() = runTest {
        val repo = buildRepo()
        repo.sendMessage("\t\n")
        assertTrue(repo.messages.value.isEmpty())
    }

    // ── Streaming invocation ──────────────────────────────────────────────

    @Test
    fun `sendMessage streaming — appends user and assistant messages`() = runTest {
        val repo = buildRepo()
        repo.setStreamingEnabled(true)

        repo.sendMessage("Stream this")

        val msgs = repo.messages.value
        assertEquals(2, msgs.size)
        assertEquals(MessageRole.User, msgs[0].role)
        assertEquals(MessageRole.Assistant, msgs[1].role)
        assertFalse(msgs[1].isStreaming)
    }

    @Test
    fun `sendMessage streaming — loading resets after completion`() = runTest {
        val repo = buildRepo()
        repo.setStreamingEnabled(true)

        repo.sendMessage("go")

        assertFalse(repo.isLoading.value)
    }

    // ── Stop generation ───────────────────────────────────────────────────

    @Test
    fun `stopGeneration — cancels pending job without throwing`() = runTest {
        val repo = buildRepo()
        // Stop before any message — must be a no-op.
        repo.stopGeneration()
        assertFalse(repo.isLoading.value)
    }

    // ── Diagnostics propagation ───────────────────────────────────────────

    @Test
    fun `diagnostics populated after blocking send`() = runTest {
        val repo = buildRepo()
        repo.setStreamingEnabled(false)

        repo.sendMessage("diagnose me")

        assertNotNull(repo.latestDiagnostics.value)
        val d = repo.latestDiagnostics.value!!
        assertNotNull(d.executionMs)
    }

    @Test
    fun `diagnostics populated after streaming send`() = runTest {
        val repo = buildRepo()
        repo.setStreamingEnabled(true)

        repo.sendMessage("stream diagnose")

        assertNotNull(repo.latestDiagnostics.value)
    }

    @Test
    fun `getLatestDiagnostics returns same object as StateFlow`() = runTest {
        val repo = buildRepo()
        repo.setStreamingEnabled(false)
        repo.sendMessage("hello")

        assertEquals(repo.latestDiagnostics.value, repo.getLatestDiagnostics())
    }

    // ── Error propagation ─────────────────────────────────────────────────

    @Test
    fun `error during blocking send — error StateFlow populated, message marked error`() = runTest {
        val throwingConnector = object : ChatCompletionConnector {
            override fun runCompletion(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
            ): InferenceResult = throw RuntimeException("Connector exploded")
        }
        val repo = buildRepo(connectorOverride = throwingConnector)

        repo.setStreamingEnabled(false)
        repo.sendMessage("trigger error")

        assertNotNull(repo.error.value)
        assertTrue(repo.messages.value.any { it.isError })
        assertFalse(repo.isLoading.value)
    }

    @Test
    fun `dismissError — clears error StateFlow`() = runTest {
        val throwingConnector = object : ChatCompletionConnector {
            override fun runCompletion(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
            ): InferenceResult = throw RuntimeException("boom")
        }
        val repo = buildRepo(connectorOverride = throwingConnector)

        repo.setStreamingEnabled(false)
        repo.sendMessage("err")
        assertNotNull(repo.error.value)

        repo.dismissError()
        assertNull(repo.error.value)
    }

    // ── Clear ─────────────────────────────────────────────────────────────

    @Test
    fun `clear — resets messages, diagnostics, and error`() = runTest {
        val repo = buildRepo()
        repo.setStreamingEnabled(false)
        repo.sendMessage("first")

        repo.clear()

        assertTrue(repo.messages.value.isEmpty())
        assertNull(repo.error.value)
        assertNull(repo.latestDiagnostics.value)
    }

    // ── Plugin enable/disable ─────────────────────────────────────────────

    @Test
    fun `getPlugins — returns plugin list`() {
        val repo = buildRepoWithPlugin()

        val plugins = repo.getPlugins()
        assertEquals(1, plugins.size)
        assertEquals("Echo", plugins[0].name)
        assertTrue(plugins[0].isEnabled)
    }

    @Test
    fun `setPluginEnabled false — plugin appears disabled in getPlugins`() {
        val repo = buildRepoWithPlugin()

        repo.setPluginEnabled("Echo", false)
        assertFalse(repo.getPlugins()[0].isEnabled)

        repo.setPluginEnabled("Echo", true)
        assertTrue(repo.getPlugins()[0].isEnabled)
    }

    // ── Model info ────────────────────────────────────────────────────────

    @Test
    fun `getModelInfo — returns non-null connector info`() {
        val repo = buildRepo()
        val info = repo.getModelInfo()
        assertNotNull(info.connectorName)
        assertNotNull(info.modelId)
    }
}
