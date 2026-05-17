package com.cortexswarm.cortexkernel

import com.cortexswarm.com.cortexswarm.cortexkernel.core.FinishReason
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ModelInfo
import com.cortexswarm.com.cortexswarm.cortexkernel.core.StreamChunk
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolCall
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatMessage
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ExecutionSettings as CoreExecutionSettings
import com.cortexswarm.com.cortexswarm.cortexkernel.core.InferenceResult as CoreInferenceResult
import com.cortexswarm.cortexkernel.agents.AgentInvokeOptions
import com.cortexswarm.cortexkernel.agents.ChatCompletionAgent
import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.connectors.InferenceResult
import com.cortexswarm.cortexkernel.connectors.isFinal
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.kernel.ServiceNotFoundException
import com.cortexswarm.cortexkernel.plugins.FunctionResult
import com.cortexswarm.cortexkernel.plugins.Plugin
import com.cortexswarm.cortexkernel.plugins.PluginRegistry
import com.cortexswarm.cortexkernel.plugins.kernelFunction
import com.cortexswarm.cortexkernel.templates.KernelPromptTemplate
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

    private val stubModelInfo = ModelInfo("stub", attributes = emptyMap())

    private fun echoPlugin() = Plugin.builder("Echo", "Echoes text")
        .addFunction(kernelFunction("echo") { args ->
            FunctionResult.Success(args["text"] ?: "")
        })
        .build()

    @Test
    fun `maxToolIterations zero skips tool loop`() {
        val connector = object : ChatCompletionConnector {
            var callCount = 0
            override fun runCompletion(
                messages: List<ChatMessage>,
                settings: CoreExecutionSettings,
            ): CoreInferenceResult {
                callCount++
                return InferenceResult(
                    toolCalls = listOf(ToolCall("cx", "Echo.echo", mapOf("text" to "hi"))),
                )
            }
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
        }
        val kernel = CortexKernel.builder()
            .addChatCompletionConnector(connector)
            .addPlugin(echoPlugin())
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
        val agent = ChatCompletionAgent(CortexKernel.builder().build())
        agent.invoke("hello")
    }

    @Test(expected = ServiceNotFoundException::class)
    fun `invokeStreaming throws when no connector registered`() = runTest {
        val agent = ChatCompletionAgent(CortexKernel.builder().build())
        agent.invokeStreaming("hello").toList()
    }

    @Test
    fun `empty plugin registry at invoke hides tools from connector`() {
        val connector = object : ChatCompletionConnector {
            var lastSettings: CoreExecutionSettings? = null
            override fun runCompletion(
                messages: List<ChatMessage>,
                settings: CoreExecutionSettings,
            ): CoreInferenceResult {
                lastSettings = settings
                return InferenceResult(text = "done")
            }
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
        }
        val kernel = CortexKernel.builder()
            .addChatCompletionConnector(connector)
            .addPlugin(echoPlugin())
            .build()
        val agent = ChatCompletionAgent(kernel = kernel)

        agent.invoke("hi", plugins = PluginRegistry())

        assertTrue(connector.lastSettings!!.tools.isEmpty())
    }

    // ── Empty / whitespace prompt ─────────────────────────────────────────

    @Test
    fun `empty prompt returns response without crashing`() {
        val connector = object : ChatCompletionConnector {
            override fun runCompletion(messages: List<ChatMessage>, settings: CoreExecutionSettings) =
                InferenceResult(text = "")
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
        }
        val agent = ChatCompletionAgent(CortexKernel.builder().addChatCompletionConnector(connector).build())
        val response = agent.invoke("")
        assertNotNull(response)
        assertEquals("", response.text)
    }

    @Test
    fun `whitespace-only prompt handled without crashing`() {
        val connector = object : ChatCompletionConnector {
            override fun runCompletion(messages: List<ChatMessage>, settings: CoreExecutionSettings) =
                InferenceResult(text = "ok")
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
        }
        val agent = ChatCompletionAgent(CortexKernel.builder().addChatCompletionConnector(connector).build())
        val response = agent.invoke("   ")
        assertNotNull(response)
    }

    // ── Connector throws ──────────────────────────────────────────────────

    @Test(expected = RuntimeException::class)
    fun `connector exception propagates out of invoke`() {
        val connector = object : ChatCompletionConnector {
            override fun runCompletion(messages: List<ChatMessage>, settings: CoreExecutionSettings): CoreInferenceResult =
                throw RuntimeException("connector down")
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
        }
        val agent = ChatCompletionAgent(CortexKernel.builder().addChatCompletionConnector(connector).build())
        agent.invoke("trigger")
    }

    @Test
    fun `connector exception propagates through invokeStreaming flow`() = runTest {
        val connector = object : ChatCompletionConnector {
            override fun runCompletion(messages: List<ChatMessage>, settings: CoreExecutionSettings): CoreInferenceResult =
                throw RuntimeException("stream down")
            override fun runCompletionStreaming(
                messages: List<ChatMessage>,
                settings: CoreExecutionSettings,
            ): Flow<StreamChunk> = flow { throw RuntimeException("stream down") }
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
        }
        val agent = ChatCompletionAgent(CortexKernel.builder().addChatCompletionConnector(connector).build())
        var caught = false
        try {
            agent.invokeStreaming("trigger").toList()
        } catch (e: RuntimeException) {
            caught = true
        }
        assertTrue(caught)
    }

    // ── Empty streaming response ──────────────────────────────────────────

    @Test
    fun `empty streaming response — only final chunk emitted`() = runTest {
        val connector = object : ChatCompletionConnector {
            override fun runCompletion(messages: List<ChatMessage>, settings: CoreExecutionSettings) =
                InferenceResult(text = "")
            override fun runCompletionStreaming(
                messages: List<ChatMessage>,
                settings: CoreExecutionSettings,
            ): Flow<StreamChunk> = flow {
                val chunk = StreamChunk("", 0, emptyMap())
                chunk.finishReason = FinishReason.STOP
                emit(chunk)
            }
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
        }
        val agent = ChatCompletionAgent(CortexKernel.builder().addChatCompletionConnector(connector).build())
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
        val connector = object : ChatCompletionConnector {
            private var call = 0
            override fun runCompletion(messages: List<ChatMessage>, settings: CoreExecutionSettings): CoreInferenceResult {
                return if (call++ == 0) {
                    InferenceResult(toolCalls = listOf(ToolCall("c1", "Empty.fn", emptyMap())))
                } else {
                    InferenceResult(text = "Done with empty result.")
                }
            }
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
        }
        val kernel = CortexKernel.builder().addChatCompletionConnector(connector).addPlugin(emptyPlugin).build()
        val agent = ChatCompletionAgent(kernel = kernel)

        val response = agent.invoke("call empty fn")

        assertEquals(1, response.toolCallLog.size)
        assertEquals("", response.toolCallLog[0].result)
        assertEquals("Done with empty result.", response.text)
    }

    // ── Sequential invocations ────────────────────────────────────────────

    @Test
    fun `sequential invocations on same agent maintain separate history turns`() {
        val connector = object : ChatCompletionConnector {
            private var call = 0
            override fun runCompletion(messages: List<ChatMessage>, settings: CoreExecutionSettings) =
                InferenceResult(text = "reply${++call}")
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
        }
        val agent = ChatCompletionAgent(CortexKernel.builder().addChatCompletionConnector(connector).build())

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

        val connector = object : ChatCompletionConnector {
            private var call = 0
            override fun runCompletion(
                messages: List<ChatMessage>,
                settings: CoreExecutionSettings,
            ): CoreInferenceResult {
                if (call++ == 0) {
                    return InferenceResult(
                        toolCalls = listOf(ToolCall("c1", "Fail.boom", emptyMap())),
                    )
                }
                return InferenceResult(text = "Recovered after failure.")
            }
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
        }

        val kernel = CortexKernel.builder()
            .addChatCompletionConnector(connector)
            .addPlugin(failPlugin)
            .build()
        val agent = ChatCompletionAgent(kernel = kernel)

        val response = agent.invoke("trigger failure")

        assertEquals("Recovered after failure.", response.text)
        assertEquals(1, response.toolCallLog.size)
        assertTrue(response.toolCallLog[0].result.startsWith("Error:"))
    }
}
