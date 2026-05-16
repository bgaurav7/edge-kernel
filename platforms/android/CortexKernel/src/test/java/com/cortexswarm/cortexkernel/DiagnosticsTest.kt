package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.agents.AgentInvokeOptions
import com.cortexswarm.cortexkernel.agents.ChatCompletionAgent
import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.connectors.InferenceResult
import com.cortexswarm.cortexkernel.connectors.ToolCall
import com.cortexswarm.cortexkernel.diagnostics.AgentDiagnostics
import com.cortexswarm.cortexkernel.diagnostics.ModelMetadata
import com.cortexswarm.cortexkernel.diagnostics.TokenUsage
import com.cortexswarm.cortexkernel.history.ChatMessage
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.plugins.FunctionResult
import com.cortexswarm.cortexkernel.plugins.KernelFunctionMetadata
import com.cortexswarm.cortexkernel.plugins.KernelParameterMetadata
import com.cortexswarm.cortexkernel.plugins.Plugin
import com.cortexswarm.cortexkernel.plugins.kernelFunction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsTest {

    // ── Test doubles ──────────────────────────────────────────────────────

    private class FixedConnector(
        private val text: String = "done",
        private val modelId: String? = "test-model",
        private val usage: TokenUsage? = null,
        private val thinking: String? = null,
    ) : ChatCompletionConnector {
        override fun runCompletion(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ) = InferenceResult(
            text = text,
            modelId = modelId,
            usage = usage,
            thinkingContent = thinking,
        )
    }

    /** Connector: first call returns a tool call, second returns text. */
    private class ToolThenTextConnector(
        private val toolText: String = "done after tool",
        private val perTurnUsage: TokenUsage = TokenUsage(10, 5),
    ) : ChatCompletionConnector {
        private var callCount = 0
        override fun runCompletion(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ): InferenceResult {
            callCount++
            return if (callCount == 1) {
                InferenceResult(
                    toolCalls = listOf(ToolCall("c1", "echo.echo", mapOf("text" to "hello"))),
                    modelId = "tool-model",
                    usage = perTurnUsage,
                )
            } else {
                InferenceResult(
                    text = toolText,
                    modelId = "tool-model",
                    usage = perTurnUsage,
                )
            }
        }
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
        val builder = CortexKernel.builder().addConnector(connector)
        if (plugin != null) builder.addPlugin(plugin)
        return builder.build()
    }

    // ── TokenUsage ────────────────────────────────────────────────────────

    @Test
    fun `TokenUsage addition`() {
        val a = TokenUsage(10, 5)
        val b = TokenUsage(20, 15)
        val sum = a + b
        assertEquals(30, sum.promptTokens)
        assertEquals(20, sum.completionTokens)
        assertEquals(50, sum.totalTokens)
    }

    @Test
    fun `TokenUsage totalTokens computed from prompt and completion`() {
        val u = TokenUsage(promptTokens = 100, completionTokens = 50)
        assertEquals(150, u.totalTokens)
    }

    @Test
    fun `TokenUsage defaults are zero`() {
        val u = TokenUsage()
        assertEquals(0, u.promptTokens)
        assertEquals(0, u.completionTokens)
        assertEquals(0, u.totalTokens)
    }

    // ── AgentDiagnostics present on every invoke ──────────────────────────

    @Test
    fun `invoke returns diagnostics when connector has no plugins`() {
        val connector = FixedConnector(usage = TokenUsage(8, 4))
        val agent = ChatCompletionAgent(buildKernel(connector))
        val response = agent.invoke("hello")
        assertNotNull(response.diagnostics)
    }

    @Test
    fun `diagnostics usage reflects connector report`() {
        val usage = TokenUsage(promptTokens = 12, completionTokens = 6)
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
        val perTurn = TokenUsage(10, 5)
        val connector = ToolThenTextConnector(perTurnUsage = perTurn)
        val agent = ChatCompletionAgent(buildKernel(connector, echoPlugin()))
        val diag = agent.invoke("trigger tool").diagnostics!!
        // 2 connector turns × (10 prompt + 5 completion)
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

    // ── ModelMetadata standalone ──────────────────────────────────────────

    @Test
    fun `ModelMetadata defaults`() {
        val meta = ModelMetadata()
        assertEquals("unknown", meta.connectorId)
        assertEquals("unknown", meta.modelId)
        assertNull(meta.contextWindow)
        assertEquals(listOf("text"), meta.modalities)
    }

    @Test
    fun `ModelMetadata custom values stored`() {
        val meta = ModelMetadata(
            connectorId = "litert",
            modelId = "gemma-3-2b",
            backend = "on-device",
            contextWindow = 8192,
        )
        assertEquals("litert", meta.connectorId)
        assertEquals("gemma-3-2b", meta.modelId)
        assertEquals("on-device", meta.backend)
        assertEquals(8192, meta.contextWindow)
    }

    @Test
    fun `AgentDiagnostics modelInfo is null by default`() {
        val diag = AgentDiagnostics()
        assertNull(diag.modelInfo)
    }

    @Test
    fun `AgentDiagnostics modelInfo can be set`() {
        val meta = ModelMetadata(connectorId = "litert", modelId = "gemma-3-2b", backend = "on-device")
        val diag = AgentDiagnostics(modelInfo = meta)
        assertEquals("litert", diag.modelInfo!!.connectorId)
        assertEquals("gemma-3-2b", diag.modelInfo.modelId)
    }
}
