package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.agents.AgentInvokeOptions
import com.cortexswarm.cortexkernel.agents.ChatCompletionAgent
import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.connectors.InferenceResult
import com.cortexswarm.cortexkernel.connectors.ToolCall
import com.cortexswarm.cortexkernel.history.ChatMessage
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.kernel.ServiceNotFoundException
import com.cortexswarm.cortexkernel.plugins.FunctionResult
import com.cortexswarm.cortexkernel.plugins.KernelFunctionMetadata
import com.cortexswarm.cortexkernel.plugins.Plugin
import com.cortexswarm.cortexkernel.plugins.PluginRegistry
import com.cortexswarm.cortexkernel.plugins.kernelFunction
import com.cortexswarm.cortexkernel.templates.KernelPromptTemplate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EdgeCaseTest {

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
                settings: ExecutionSettings,
            ): InferenceResult {
                callCount++
                return InferenceResult(
                    toolCalls = listOf(ToolCall("cx", "Echo.echo", mapOf("text" to "hi"))),
                )
            }
        }
        val kernel = CortexKernel.builder()
            .addConnector(connector)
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
            var lastSettings: ExecutionSettings? = null
            override fun runCompletion(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
            ): InferenceResult {
                lastSettings = settings
                return InferenceResult(text = "done")
            }
        }
        val kernel = CortexKernel.builder()
            .addConnector(connector)
            .addPlugin(echoPlugin())
            .build()
        val agent = ChatCompletionAgent(kernel = kernel)

        agent.invoke("hi", plugins = PluginRegistry())

        assertTrue(connector.lastSettings!!.tools.isEmpty())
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
                settings: ExecutionSettings,
            ): InferenceResult {
                if (call++ == 0) {
                    return InferenceResult(
                        toolCalls = listOf(ToolCall("c1", "Fail.boom", emptyMap())),
                    )
                }
                return InferenceResult(text = "Recovered after failure.")
            }
        }

        val kernel = CortexKernel.builder()
            .addConnector(connector)
            .addPlugin(failPlugin)
            .build()
        val agent = ChatCompletionAgent(kernel = kernel)

        val response = agent.invoke("trigger failure")

        assertEquals("Recovered after failure.", response.text)
        assertEquals(1, response.toolCallLog.size)
        assertTrue(response.toolCallLog[0].result.startsWith("Error:"))
    }
}
