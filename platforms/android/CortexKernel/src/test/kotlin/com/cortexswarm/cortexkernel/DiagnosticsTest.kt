package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.connectors.*
import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.StreamingListener
import com.cortexswarm.cortexkernel.agents.ChatCompletionAgent
import com.cortexswarm.cortexkernel.diagnostics.AgentDiagnostics
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.plugins.FunctionResult
import com.cortexswarm.cortexkernel.plugins.KernelParameterMetadata
import com.cortexswarm.cortexkernel.plugins.Plugin
import com.cortexswarm.cortexkernel.plugins.kernelFunction
import com.cortexswarm.cortexkernel.testing.StubChatCompletionConnector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsTest {

    // ── Test doubles ──────────────────────────────────────────────────────

    private class FixedConnector(
        private val text: String = "done",
        private val modelId: String = "test-model",
        private val usage: TokenUsage? = null,
        private val thinking: String? = null,
    ) : StubChatCompletionConnector() {
        override fun runCompletion(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ) = makeInferenceResult(
            text = text,
            usage = usage,
            metadata = if (thinking != null) mapOf(MetadataKeys.THINKING to thinking) else emptyMap(),
        )

        override fun runCompletionStreaming(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
            listener: StreamingListener
        ) {
            val chunk = StreamChunk(text, 0, if (thinking != null) mapOf(MetadataKeys.THINKING to thinking) else emptyMap())
            chunk.finishReason = FinishReason.STOP
            listener.onChunk(chunk)
            listener.onComplete(usage)
        }

        override fun fetchModelInfo(): ModelInfo =
            ModelInfo(modelId, emptyMap())

        override fun fetchModelId(): String = modelId
        override fun fetchAttributes(): Map<String, String> = emptyMap()
        override fun cancel() {}
    }

    private class ToolThenTextConnector(
        private val toolText: String = "done after tool",
        private val perTurnUsage: TokenUsage = TokenUsage(10, 5, 15),
    ) : StubChatCompletionConnector() {
        private var callCount = 0

        override fun runCompletion(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ): InferenceResult {
            callCount++
            return if (callCount == 1) {
                makeInferenceResult(
                    text = "",
                    toolCalls = listOf(ToolCall("c1", "echo.echo", mapOf("text" to "hello"))),
                    usage = perTurnUsage,
                )
            } else {
                makeInferenceResult(text = toolText, usage = perTurnUsage)
            }
        }

        override fun runCompletionStreaming(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
            listener: StreamingListener
        ) {
            callCount++
            if (callCount == 1) {
                val chunk = StreamChunk("", 0, emptyMap())
                chunk.finishReason = FinishReason.TOOL_CALL
                chunk.toolCallChunk = ToolCallChunk(0, "{\"text\":\"hello\"}").apply { 
                    id = "c1"
                    name = "echo.echo"
                }
                listener.onChunk(chunk)
            } else {
                val chunk = StreamChunk(toolText, 0, emptyMap())
                chunk.finishReason = FinishReason.STOP
                listener.onChunk(chunk)
            }
            listener.onComplete(perTurnUsage)
        }

        override fun fetchModelInfo(): ModelInfo =
            ModelInfo("tool-model", emptyMap())

        override fun fetchModelId(): String = "tool-model"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
        override fun cancel() {}
    }

    private fun echoPlugin(): Plugin = Plugin.builder("echo", "Echoes input")
        .addFunction(
            kernelFunction(
                name = "echo",
                description = "Echoes text",
                parameters = listOf(KernelParameterMetadata("text", "text to echo")),
            ) { args -> FunctionResult.Success(args["text"] ?: "") }
        )
        .build()

    private fun buildKernel(connector: ChatCompletionConnector, plugin: Plugin? = null): CortexKernel {
        val builder = CortexKernel.builder().withChatCompletion(connector)
        if (plugin != null) builder.withPlugin(plugin)
        return builder.build()
    }

    // ── TokenUsage helpers ────────────────────────────────────────────────

    @Test
    fun `TokenUsage plus extension accumulates counts`() {
        val a = TokenUsage(10, 5, 15)
        val b = TokenUsage(20, 15, 35)
        val sum = a + b
        assertEquals(30, sum.promptTokens)
        assertEquals(20, sum.completionTokens)
        assertEquals(50, sum.totalTokens)
    }

    // ── AgentDiagnostics present on every invoke ──────────────────────────

    @Test
    fun `invoke returns diagnostics`() {
        val connector = FixedConnector(usage = TokenUsage(8, 4, 12))
        val agent = ChatCompletionAgent(buildKernel(connector))
        val response = agent.invoke("hello")
        assertNotNull(response.diagnostics)
    }

    @Test
    fun `diagnostics usage reflects connector report`() {
        val usage = TokenUsage(12, 6, 18)
        val connector = FixedConnector(usage = usage)
        val agent = ChatCompletionAgent(buildKernel(connector))
        val diag = agent.invoke("hello").diagnostics!!
        assertEquals(12, diag.usage!!.promptTokens)
        assertEquals(6, diag.usage.completionTokens)
        assertEquals(18, diag.usage.totalTokens)
    }

    @Test
    fun `diagnostics usage is null when connector does not report it`() {
        val connector = FixedConnector(usage = null)
        val agent = ChatCompletionAgent(buildKernel(connector))
        val diag = agent.invoke("hi").diagnostics!!
        assertNull(diag.usage)
    }

    @Test
    fun `diagnostics thinking propagated from connector`() {
        val connector = FixedConnector(thinking = "Let me reason about this...")
        val agent = ChatCompletionAgent(buildKernel(connector))
        val diag = agent.invoke("think").diagnostics!!
        assertEquals("Let me reason about this...", diag.thinking)
    }

    @Test
    fun `diagnostics thinking is null when connector omits it`() {
        val connector = FixedConnector()
        val agent = ChatCompletionAgent(buildKernel(connector))
        assertNull(agent.invoke("hi").diagnostics!!.thinking)
    }

    // ── Timings ───────────────────────────────────────────────────────────

    @Test
    fun `diagnostics timings total ms is non-negative`() {
        val agent = ChatCompletionAgent(buildKernel(FixedConnector()))
        val timings = agent.invoke("hi").diagnostics!!.timings!!
        assertTrue(timings.totalMs >= 0)
    }

    @Test
    fun `diagnostics timings iteration count is 1 for plain invoke`() {
        val agent = ChatCompletionAgent(buildKernel(FixedConnector()))
        val timings = agent.invoke("hi").diagnostics!!.timings!!
        assertEquals(1, timings.iterationCount)
    }

    // ── Tool-call loop diagnostics ────────────────────────────────────────

    @Test
    fun `diagnostics tool calls populated after tool loop`() {
        val connector = ToolThenTextConnector()
        val agent = ChatCompletionAgent(buildKernel(connector, echoPlugin()))
        val diag = agent.invoke("trigger tool").diagnostics!!
        assertEquals(1, diag.toolCalls.size)
        assertEquals("echo.echo", diag.toolCalls[0].call.name)
        assertEquals("hello", diag.toolCalls[0].result)
    }

    @Test
    fun `diagnostics usage accumulates across tool iterations`() {
        val perTurn = TokenUsage(10, 5, 15)
        val connector = ToolThenTextConnector(perTurnUsage = perTurn)
        val agent = ChatCompletionAgent(buildKernel(connector, echoPlugin()))
        val diag = agent.invoke("trigger tool").diagnostics!!
        assertEquals(20, diag.usage!!.promptTokens)
        assertEquals(10, diag.usage.completionTokens)
    }

    @Test
    fun `diagnostics iteration count equals tool turns plus final`() {
        val connector = ToolThenTextConnector()
        val agent = ChatCompletionAgent(buildKernel(connector, echoPlugin()))
        val diag = agent.invoke("trigger").diagnostics!!
        assertEquals(2, diag.timings!!.iterationCount)
    }

    // ── ModelInfo (replaces ModelInfo) ────────────────────────────────

    @Test
    fun `diagnostics modelInfo populated from fetchModelInfo`() {
        val connector = FixedConnector(modelId = "gemma-3-2b")
        val agent = ChatCompletionAgent(buildKernel(connector))
        val diag = agent.invoke("hello").diagnostics!!
        assertNotNull(diag.modelInfo)
        assertEquals("gemma-3-2b", diag.modelInfo!!.modelId)
    }

    @Test
    fun `AgentDiagnostics modelInfo is null by default`() {
        val diag = AgentDiagnostics()
        assertNull(diag.modelInfo)
    }

    @Test
    fun `AgentDiagnostics can carry Core ModelInfo`() {
        val info = ModelInfo("litert-gemma", attributes = mapOf("context_length" to "8192"))
        val diag = AgentDiagnostics(modelInfo = info)
        assertEquals("litert-gemma", diag.modelInfo!!.modelId)
        assertEquals("8192", diag.modelInfo.attributes["context_length"])
    }

    @Test
    fun `AgentResponse modelId derives from diagnostics modelInfo`() {
        val connector = FixedConnector(modelId = "gemma-3n")
        val agent = ChatCompletionAgent(buildKernel(connector))
        val response = agent.invoke("hello")
        assertEquals("gemma-3n", response.modelId)
    }
}
