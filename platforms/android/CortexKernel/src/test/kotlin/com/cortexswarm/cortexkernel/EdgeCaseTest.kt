package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.StreamingListener
import com.cortexswarm.cortexkernel.connectors.*
import com.cortexswarm.cortexkernel.agents.AgentInvokeOptions
import com.cortexswarm.cortexkernel.agents.ChatCompletionAgent
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.kernel.ServiceNotFoundException
import com.cortexswarm.cortexkernel.plugins.FunctionResult
import com.cortexswarm.cortexkernel.plugins.Plugin
import com.cortexswarm.cortexkernel.plugins.PluginRegistry
import com.cortexswarm.cortexkernel.plugins.kernelFunction
import com.cortexswarm.cortexkernel.templates.KernelPromptTemplate
import com.cortexswarm.cortexkernel.testing.StubChatCompletionConnector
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
class EdgeCaseTest {

    private val stubModelInfo = ModelInfo("stub", emptyMap())

    private fun echoPlugin() = Plugin.builder("Echo", "Echoes text")
        .addFunction(kernelFunction("echo") { args ->
            FunctionResult.Success(args["text"] ?: "")
        })
        .build()

    @Test
    fun `maxToolIterations zero skips tool loop`() {
        val connector = object : StubChatCompletionConnector() {
            var callCount = 0
            override fun runCompletion(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
            ): InferenceResult {
                callCount++
                return InferenceResult(
                    "",
                    FinishReason.STOP,
                    listOf(ToolCall("cx", "Echo.echo", mapOf("text" to "hi"))),
                    emptyMap()
                )
            }
            override fun runCompletionStreaming(messages: List<ChatMessage>, settings: ExecutionSettings, listener: StreamingListener) {
                listener.onComplete(null)
            }
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
            override fun fetchModelId(): String = "stub"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
        override fun cancel() {}
    }
        val kernel = CortexKernel.builder()
            .withChatCompletion(connector)
            .withPlugin(echoPlugin())
            .build()
        val agent = ChatCompletionAgent(kernel = kernel)

        val response = agent.invoke("go", AgentInvokeOptions(maxToolIterations = 0))

        assertTrue(response.toolCallLog.isEmpty())
    }

    @Test
    fun `empty variable map leaves placeholders unchanged`() {
        val t = KernelPromptTemplate(template = "Hello {{name}}, you are {{age}}.")
        assertEquals("Hello {{name}}, you are {{age}}.", t.render(emptyMap()))
    }

    @Test
    fun `render with missing variable leaves placeholder`() {
        val t = KernelPromptTemplate(template = "Hello {{name}}!")
        assertEquals("Hello {{name}}!", t.render())
    }

    @Test(expected = ServiceNotFoundException::class)
    fun `invoke throws when no connector registered`() {
        val agent = ChatCompletionAgent(CortexKernel.builder().build(allowMissingChatCompletion = true))
        agent.invoke("hello")
    }

    @Test(expected = ServiceNotFoundException::class)
    fun `invokeStreaming throws when no connector registered`() = runTest {
        val agent = ChatCompletionAgent(CortexKernel.builder().build(allowMissingChatCompletion = true))
        agent.invokeStreaming("hello").toList()
    }

    @Test
    fun `empty plugin registry at invoke hides tools from connector`() {
        val connector = object : StubChatCompletionConnector() {
            var lastSettings: ExecutionSettings? = null
            override fun runCompletion(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
            ): InferenceResult {
                lastSettings = settings
                return InferenceResult("done", FinishReason.STOP, emptyList(), emptyMap())
            }
            override fun runCompletionStreaming(messages: List<ChatMessage>, settings: ExecutionSettings, listener: StreamingListener) {
                listener.onComplete(null)
            }
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
            override fun fetchModelId(): String = "stub"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
        override fun cancel() {}
    }
        val kernel = CortexKernel.builder()
            .withChatCompletion(connector)
            .withPlugin(echoPlugin())
            .build()
        val agent = ChatCompletionAgent(kernel = kernel)

        agent.invoke("hi", plugins = PluginRegistry())

        assertTrue(connector.lastSettings!!.tools.isEmpty())
    }

    // ── Empty / whitespace prompt ─────────────────────────────────────────

    @Test
    fun `empty prompt returns response without crashing`() {
        val connector = object : StubChatCompletionConnector() {
            override fun runCompletion(messages: List<ChatMessage>, settings: ExecutionSettings) =
                InferenceResult("", FinishReason.STOP, emptyList(), emptyMap())
            override fun runCompletionStreaming(messages: List<ChatMessage>, settings: ExecutionSettings, listener: StreamingListener) {
                listener.onComplete(null)
            }
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
            override fun fetchModelId(): String = "stub"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
        override fun cancel() {}
    }
        val agent = ChatCompletionAgent(CortexKernel.builder().withChatCompletion(connector).build())
        val response = agent.invoke("")
        assertNotNull(response)
        assertEquals("", response.text)
    }

    @Test
    fun `whitespace-only prompt handled without crashing`() {
        val connector = object : StubChatCompletionConnector() {
            override fun runCompletion(messages: List<ChatMessage>, settings: ExecutionSettings) =
                InferenceResult("ok", FinishReason.STOP, emptyList(), emptyMap())
            override fun runCompletionStreaming(messages: List<ChatMessage>, settings: ExecutionSettings, listener: StreamingListener) {
                listener.onComplete(null)
            }
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
            override fun fetchModelId(): String = "stub"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
        override fun cancel() {}
    }
        val agent = ChatCompletionAgent(CortexKernel.builder().withChatCompletion(connector).build())
        val response = agent.invoke("   ")
        assertNotNull(response)
    }

    // ── Connector throws ──────────────────────────────────────────────────

    @Test(expected = RuntimeException::class)
    fun `connector exception propagates out of invoke`() {
        val connector = object : StubChatCompletionConnector() {
            override fun runCompletion(messages: List<ChatMessage>, settings: ExecutionSettings): InferenceResult =
                throw RuntimeException("connector down")
            override fun runCompletionStreaming(messages: List<ChatMessage>, settings: ExecutionSettings, listener: StreamingListener) {
                throw RuntimeException("connector down")
            }
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
            override fun fetchModelId(): String = "stub"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
        override fun cancel() {}
    }
        val agent = ChatCompletionAgent(CortexKernel.builder().withChatCompletion(connector).build())
        agent.invoke("trigger")
    }

    @Test
    fun `connector exception propagates through invokeStreaming flow`() = runTest {
        val connector = object : StubChatCompletionConnector() {
            override fun runCompletion(messages: List<ChatMessage>, settings: ExecutionSettings): InferenceResult =
                throw RuntimeException("stream down")
            override fun runCompletionStreaming(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
                listener: StreamingListener
            ) {
                listener.onError("stream down")
            }
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
            override fun fetchModelId(): String = "stub"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
        override fun cancel() {}
    }
        val agent = ChatCompletionAgent(CortexKernel.builder().withChatCompletion(connector).build())
        var caught = false
        try {
            agent.invokeStreaming("trigger").toList()
        } catch (e: Exception) {
            caught = true
        }
        assertTrue(caught)
    }

    // ── Empty streaming response ──────────────────────────────────────────

    @Test
    fun `empty streaming response — only final chunk emitted`() = runTest {
        val connector = object : StubChatCompletionConnector() {
            override fun runCompletion(messages: List<ChatMessage>, settings: ExecutionSettings) =
                InferenceResult("", FinishReason.STOP, emptyList(), emptyMap())
            override fun runCompletionStreaming(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
                listener: StreamingListener
            ) {
                val chunk = StreamChunk("", 0, emptyMap())
                chunk.finishReason = FinishReason.STOP
                listener.onChunk(chunk)
                listener.onComplete(null)
            }
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
            override fun fetchModelId(): String = "stub"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
        override fun cancel() {}
    }
        val agent = ChatCompletionAgent(CortexKernel.builder().withChatCompletion(connector).build())
        val chunks = agent.invokeStreaming("empty").toList()
        assertEquals(1, chunks.size)
        assertTrue(chunks[0].isFinal)
    }

    // ── Empty tool result ─────────────────────────────────────────────────

    @Test
    fun `empty tool result propagated as empty string in tool log`() {
        val emptyPlugin = Plugin.builder("Empty")
            .addFunction(kernelFunction("fn") { FunctionResult.Success("") })
            .build()
        val connector = object : StubChatCompletionConnector() {
            private var call = 0
            override fun runCompletion(messages: List<ChatMessage>, settings: ExecutionSettings): InferenceResult {
                return if (call++ == 0) {
                    InferenceResult("", FinishReason.STOP, listOf(ToolCall("c1", "Empty.fn", emptyMap())), emptyMap())
                } else {
                    InferenceResult("Done with empty result.", FinishReason.STOP, emptyList(), emptyMap())
                }
            }
            override fun runCompletionStreaming(messages: List<ChatMessage>, settings: ExecutionSettings, listener: StreamingListener) {
                listener.onComplete(null)
            }
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
            override fun fetchModelId(): String = "stub"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
        override fun cancel() {}
    }
        val kernel = CortexKernel.builder().withChatCompletion(connector).withPlugin(emptyPlugin).build()
        val agent = ChatCompletionAgent(kernel = kernel)

        val response = agent.invoke("call empty fn")

        assertEquals(1, response.toolCallLog.size)
        assertEquals("", response.toolCallLog[0].result)
        assertEquals("Done with empty result.", response.text)
    }

    // ── Sequential invocations ────────────────────────────────────────────

    @Test
    fun `sequential invocations on same agent maintain separate history turns`() {
        val connector = object : StubChatCompletionConnector() {
            private var call = 0
            override fun runCompletion(messages: List<ChatMessage>, settings: ExecutionSettings) =
                InferenceResult("reply${++call}", FinishReason.STOP, emptyList(), emptyMap())
            override fun runCompletionStreaming(messages: List<ChatMessage>, settings: ExecutionSettings, listener: StreamingListener) {
                listener.onComplete(null)
            }
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
            override fun fetchModelId(): String = "stub"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
        override fun cancel() {}
    }
        val agent = ChatCompletionAgent(CortexKernel.builder().withChatCompletion(connector).build())

        val r1 = agent.invoke("first")
        val r2 = agent.invoke("second")

        assertEquals("reply1", r1.text)
        assertEquals("reply2", r2.text)
    }

    @Test
    fun `plugin failure result continues tool loop`() {
        val failPlugin = Plugin.builder("Fail")
            .addFunction(kernelFunction("boom") { FunctionResult.Error("deliberate failure") })
            .build()

        val connector = object : StubChatCompletionConnector() {
            private var call = 0
            override fun runCompletion(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
            ): InferenceResult {
                if (call++ == 0) {
                    return InferenceResult(
                        "",
                        FinishReason.STOP,
                        listOf(ToolCall("c1", "Fail.boom", emptyMap())),
                        emptyMap()
                    )
                }
                return InferenceResult("Recovered after failure.", FinishReason.STOP, emptyList(), emptyMap())
            }
            override fun runCompletionStreaming(messages: List<ChatMessage>, settings: ExecutionSettings, listener: StreamingListener) {
                listener.onComplete(null)
            }
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
            override fun fetchModelId(): String = "stub"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
        override fun cancel() {}
    }

        val kernel = CortexKernel.builder()
            .withChatCompletion(connector)
            .withPlugin(failPlugin)
            .build()
        val agent = ChatCompletionAgent(kernel = kernel)

        val response = agent.invoke("trigger failure")

        assertEquals("Recovered after failure.", response.text)
        assertEquals(1, response.toolCallLog.size)
        assertTrue(response.toolCallLog[0].result.startsWith("Error:"))
    }
}
