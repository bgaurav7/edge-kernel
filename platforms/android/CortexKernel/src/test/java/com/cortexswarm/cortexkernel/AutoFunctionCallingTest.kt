package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.connectors.*
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatCompletionConnector
import com.cortexswarm.com.cortexswarm.cortexkernel.core.StreamingListener
import com.cortexswarm.cortexkernel.agents.AgentInvokeOptions
import com.cortexswarm.cortexkernel.agents.ChatCompletionAgent
import com.cortexswarm.cortexkernel.history.ChatHistory
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.planning.AutoFunctionCalling
import com.cortexswarm.cortexkernel.planning.ToolCallRecord
import com.cortexswarm.cortexkernel.plugins.FunctionResult
import com.cortexswarm.cortexkernel.plugins.KernelParameterMetadata
import com.cortexswarm.cortexkernel.plugins.Plugin
import com.cortexswarm.cortexkernel.plugins.PluginRegistry
import com.cortexswarm.cortexkernel.plugins.kernelFunction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import com.cortexswarm.cortexkernel.connectors.isFinal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoFunctionCallingTest {

    private class ScriptedConnector(vararg val responses: InferenceResult) : ChatCompletionConnector {
        private var index = 0
        var lastSettings: ExecutionSettings? = null

        override fun runCompletion(messages: List<ChatMessage>, settings: ExecutionSettings): InferenceResult {
            lastSettings = settings
            return responses[index++]
        }

        override fun runCompletionStreaming(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
            listener: StreamingListener
        ) {
            lastSettings = settings
            val res = responses[index++]
            val chunk = StreamChunk(res.text, 0, emptyMap())
            chunk.finishReason = res.finishReason
            listener.onChunk(chunk)
            listener.onComplete(null)
        }

        override fun fetchModelInfo(): ModelInfo = ModelInfo("test-model", emptyMap())
        override fun fetchModelId(): String = "test-model"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
    }

    private fun kernel(vararg responses: InferenceResult): CortexKernel {
        val connector = ScriptedConnector(*responses)
        return CortexKernel.builder().withChatCompletion(connector).build()
    }

    @Test
    fun `executes single tool call loop`() {
        val kernel = kernel(
            InferenceResult("", FinishReason.STOP, listOf(ToolCall("c1", "Weather.getForecast", mapOf("city" to "Mumbai"))), emptyMap()),
            InferenceResult("It is Sunny, 30°C in Mumbai.", FinishReason.STOP, emptyList(), emptyMap())
        )
        val plugins = Plugin.builder("Weather")
            .addFunction(kernelFunction("getForecast") { FunctionResult.Success("Sunny, 30°C") })
            .build()
        kernel.plugins.add(plugins)

        val afc = AutoFunctionCalling()
        val outcome = afc.execute(ChatHistory(), kernel.getRequiredService(), kernel.plugins, defaultExecutionSettings())

        assertEquals("It is Sunny, 30°C in Mumbai.", outcome.text)
        assertEquals(1, outcome.toolCallLog.size)
        assertEquals("Weather.getForecast", outcome.toolCallLog[0].call.name)
    }

    @Test
    fun `stops when max iterations reached`() {
        val infiniteToolCall = InferenceResult(
            "", FinishReason.STOP, listOf(ToolCall("c1", "Loop.call", emptyMap())), emptyMap()
        )
        val connector = ScriptedConnector(infiniteToolCall, infiniteToolCall, infiniteToolCall)
        val history = ChatHistory()
        val plugins = PluginRegistry().apply {
            add(Plugin.builder("Loop")
                .addFunction(kernelFunction("call") { FunctionResult.Success("again") })
                .build())
        }

        val afc = AutoFunctionCalling(maxIterations = 2)
        val outcome = afc.execute(history, connector, plugins, defaultExecutionSettings())

        assertEquals(2, outcome.iterationCount)
        assertTrue(outcome.text.contains("Maximum tool iterations"))
    }

    @Test
    fun `executeStreaming forwards chunks from channelFlow connector`() = runBlocking {
        val deltas = listOf("hello", " world")
        val connector = object : ChatCompletionConnector {
            override fun runCompletion(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
            ): InferenceResult = makeInferenceResult(text = deltas.joinToString(""))

            override fun runCompletionStreaming(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
                listener: StreamingListener
            ) {
                deltas.forEachIndexed { index, text ->
                    listener.onChunk(StreamChunk(text, index, emptyMap()))
                }
                val final = StreamChunk("", deltas.size, emptyMap())
                final.finishReason = FinishReason.STOP
                listener.onChunk(final)
                listener.onComplete(null)
            }

            override fun fetchModelInfo(): ModelInfo = ModelInfo("test", emptyMap())
            override fun fetchModelId(): String = "test"
            override fun fetchAttributes(): Map<String, String> = emptyMap()
        }
        val plugins = PluginRegistry().apply {
            add(
                Plugin.builder("Echo")
                    .addFunction(kernelFunction("echo") { FunctionResult.Success("ok") })
                    .build(),
            )
        }
        val collected = AutoFunctionCalling()
            .executeStreaming(ChatHistory(), connector, plugins, defaultExecutionSettings())
            .toList()

        assertEquals(deltas, collected.filter { !it.isFinal }.map { it.text })
        assertTrue(collected.last().isFinal)
    }

    @Test
    fun `buildToolDefinitions populates enumValues and returnDescription`() {
        val plugin = Plugin.builder("Weather", "Weather data")
            .addFunction(
                kernelFunction(
                    name = "getForecast",
                    description = "Forecast",
                    parameters = listOf(
                        KernelParameterMetadata(
                            "unit",
                            "Temperature unit",
                            enumValues = listOf("C", "F"),
                        ),
                    ),
                    returnDescription = "Current conditions string",
                ) { FunctionResult.Success("ok") },
            )
            .build()
        val registry = PluginRegistry().apply { add(plugin) }
        val connector = ScriptedConnector(makeInferenceResult(text = "done"))
        val afc = AutoFunctionCalling()
        afc.execute(ChatHistory(), connector, registry, defaultExecutionSettings())
        val tool = connector.lastSettings!!.tools.single()
        assertEquals(listOf("C", "F"), tool.parameters.single().enumValues)
        assertEquals("Current conditions string", tool.returnDescription)
    }
}
