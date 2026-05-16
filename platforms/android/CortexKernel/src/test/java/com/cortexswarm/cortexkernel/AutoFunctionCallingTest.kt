package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.agents.AgentInvokeOptions
import com.cortexswarm.cortexkernel.agents.ChatCompletionAgent
import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.connectors.InferenceResult
import com.cortexswarm.cortexkernel.connectors.ToolCall
import com.cortexswarm.cortexkernel.history.ChatMessage
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.planning.AutoFunctionCalling
import com.cortexswarm.cortexkernel.plugins.FunctionResult
import com.cortexswarm.cortexkernel.plugins.KernelParameterMetadata
import com.cortexswarm.cortexkernel.plugins.Plugin
import com.cortexswarm.cortexkernel.plugins.kernelFunction
import com.cortexswarm.cortexkernel.connectors.StreamingChunk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AutoFunctionCallingTest {

    // ── Helpers ───────────────────────────────────────────────────────────

    private fun weatherPlugin() = Plugin.builder("Weather", "Provides weather data")
        .addFunction(kernelFunction(
            name = "getForecast",
            description = "Returns weather for a city",
            parameters = listOf(KernelParameterMetadata("city", "City name")),
        ) { args ->
            FunctionResult.Success("Sunny, 30°C in ${args["city"] ?: "unknown"}")
        })
        .build()

    private fun calcPlugin() = Plugin.builder("Calc", "Simple arithmetic")
        .addFunction(kernelFunction(
            name = "add",
            description = "Adds two numbers",
            parameters = listOf(
                KernelParameterMetadata("a", "First number"),
                KernelParameterMetadata("b", "Second number"),
            ),
        ) { args ->
            val a = args["a"]?.toDoubleOrNull() ?: 0.0
            val b = args["b"]?.toDoubleOrNull() ?: 0.0
            FunctionResult.Success((a + b).toString())
        })
        .build()

    /**
     * Scripted connector: returns each [turns] entry in sequence.
     * Validates tool schemas are injected into settings on turns that have tools.
     */
    private class ScriptedConnector(
        private vararg val turns: InferenceResult,
    ) : ChatCompletionConnector {
        var callCount = 0
        var streamingCallCount = 0
        val capturedSettings = mutableListOf<ExecutionSettings>()

        override fun runCompletion(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ): InferenceResult {
            capturedSettings += settings
            return turns[callCount++]
        }

        override fun runCompletionStreaming(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ): Flow<StreamingChunk> {
            streamingCallCount++
            return flow {
                emit(StreamingChunk(textDelta = "streamed"))
                emit(StreamingChunk(textDelta = "", isFinal = true))
            }
        }
    }

    // ── Single tool call ──────────────────────────────────────────────────

    @Test
    fun `single tool call — model requests function, result injected, final text returned`() {
        val connector = ScriptedConnector(
            InferenceResult(toolCalls = listOf(ToolCall("c1", "Weather.getForecast", mapOf("city" to "Mumbai")))),
            InferenceResult(text = "It is Sunny, 30°C in Mumbai."),
        )
        val kernel = CortexKernel.builder()
            .addConnector(connector)
            .addPlugin(weatherPlugin())
            .build()
        val agent = ChatCompletionAgent(kernel = kernel, instructions = "You are a weather assistant.")

        val response = agent.invoke("What is the weather in Mumbai?")

        assertEquals("It is Sunny, 30°C in Mumbai.", response.text)
        assertEquals(1, response.toolCallLog.size)
        assertEquals("Weather.getForecast", response.toolCallLog[0].call.name)
        assertEquals("Sunny, 30°C in Mumbai", response.toolCallLog[0].result)
    }

    @Test
    fun `tool schemas injected into ExecutionSettings when plugins registered`() {
        val connector = ScriptedConnector(
            InferenceResult(text = "No tools needed."),
        )
        val kernel = CortexKernel.builder()
            .addConnector(connector)
            .addPlugin(weatherPlugin())
            .build()
        val agent = ChatCompletionAgent(kernel = kernel)

        agent.invoke("Hello")

        val settings = connector.capturedSettings.first()
        assertEquals(1, settings.tools.size)
        assertEquals("Weather.getForecast", settings.tools[0].name)
        assertEquals(1, settings.tools[0].parameters.size)
        assertEquals("city", settings.tools[0].parameters[0].name)
    }

    @Test
    fun `no tool schemas sent when no plugins registered`() {
        val connector = ScriptedConnector(InferenceResult(text = "Hello!"))
        val kernel = CortexKernel.builder().addConnector(connector).build()
        val agent = ChatCompletionAgent(kernel = kernel)

        agent.invoke("Hello")

        assertTrue(connector.capturedSettings.first().tools.isEmpty())
    }

    // ── Multi-step tool calls ─────────────────────────────────────────────

    @Test
    fun `multi-step — two sequential tool calls before final answer`() {
        val connector = ScriptedConnector(
            InferenceResult(toolCalls = listOf(ToolCall("c1", "Weather.getForecast", mapOf("city" to "Delhi")))),
            InferenceResult(toolCalls = listOf(ToolCall("c2", "Weather.getForecast", mapOf("city" to "Bangalore")))),
            InferenceResult(text = "Delhi: Sunny; Bangalore: Cloudy."),
        )
        val kernel = CortexKernel.builder()
            .addConnector(connector)
            .addPlugin(weatherPlugin())
            .build()
        val agent = ChatCompletionAgent(kernel = kernel)

        val response = agent.invoke("Compare weather in Delhi and Bangalore.")

        assertEquals("Delhi: Sunny; Bangalore: Cloudy.", response.text)
        assertEquals(2, response.toolCallLog.size)
        assertEquals("Weather.getForecast", response.toolCallLog[0].call.name)
        assertEquals("Delhi", response.toolCallLog[0].call.arguments["city"])
        assertEquals("Bangalore", response.toolCallLog[1].call.arguments["city"])
        assertEquals(3, connector.callCount)
    }

    @Test
    fun `parallel tool calls — multiple calls in single turn`() {
        val connector = ScriptedConnector(
            InferenceResult(toolCalls = listOf(
                ToolCall("c1", "Calc.add", mapOf("a" to "2", "b" to "3")),
                ToolCall("c2", "Calc.add", mapOf("a" to "10", "b" to "20")),
            )),
            InferenceResult(text = "First sum is 5.0, second sum is 30.0."),
        )
        val kernel = CortexKernel.builder()
            .addConnector(connector)
            .addPlugin(calcPlugin())
            .build()
        val agent = ChatCompletionAgent(kernel = kernel)

        val response = agent.invoke("Add 2+3 and 10+20.")

        assertEquals("First sum is 5.0, second sum is 30.0.", response.text)
        assertEquals(2, response.toolCallLog.size)
        assertEquals("5.0", response.toolCallLog[0].result)
        assertEquals("30.0", response.toolCallLog[1].result)
    }

    // ── Iteration limit ───────────────────────────────────────────────────

    @Test
    fun `iteration limit — forces final call without tools when maxIterations reached`() {
        val infiniteToolCall = InferenceResult(
            toolCalls = listOf(ToolCall("cx", "Weather.getForecast", mapOf("city" to "X"))),
        )
        val forcedFinalText = InferenceResult(text = "Forced final response.")

        // 2 tool-call rounds + 1 forced final = 3 connector calls total
        val connector = ScriptedConnector(
            infiniteToolCall,
            infiniteToolCall,
            forcedFinalText,
        )
        val kernel = CortexKernel.builder()
            .addConnector(connector)
            .addPlugin(weatherPlugin())
            .build()
        val agent = ChatCompletionAgent(kernel = kernel)

        val response = agent.invoke(
            "Loop forever.",
            AgentInvokeOptions(maxToolIterations = 2),
        )

        assertEquals("Forced final response.", response.text)
        assertEquals(2, response.toolCallLog.size)
        assertEquals(3, connector.callCount)
        // Final forced call must NOT carry tool schemas
        assertTrue(connector.capturedSettings.last().tools.isEmpty())
    }

    // ── Unknown function graceful fallback ────────────────────────────────

    @Test
    fun `unknown function call recorded as error result and loop continues`() {
        val connector = ScriptedConnector(
            InferenceResult(toolCalls = listOf(ToolCall("c1", "Ghost.noSuchFn", emptyMap()))),
            InferenceResult(text = "I could not find that function."),
        )
        val kernel = CortexKernel.builder()
            .addConnector(connector)
            .addPlugin(weatherPlugin())
            .build()
        val agent = ChatCompletionAgent(kernel = kernel)

        val response = agent.invoke("Call a function that doesn't exist.")

        assertEquals("I could not find that function.", response.text)
        assertEquals(1, response.toolCallLog.size)
        assertTrue(response.toolCallLog[0].result.startsWith("Error:"))
    }

    // ── toolCallLog empty when no tools triggered ─────────────────────────

    @Test
    fun `toolCallLog empty when model returns text directly`() {
        val connector = ScriptedConnector(InferenceResult(text = "No tools needed."))
        val kernel = CortexKernel.builder()
            .addConnector(connector)
            .addPlugin(weatherPlugin())
            .build()
        val agent = ChatCompletionAgent(kernel = kernel)

        val response = agent.invoke("How are you?")

        assertTrue(response.toolCallLog.isEmpty())
        assertEquals("No tools needed.", response.text)
    }

    // ── AutoFunctionCalling unit tests ────────────────────────────────────

    @Test
    fun `AutoFunctionCalling DEFAULT_MAX_ITERATIONS is 10`() {
        assertEquals(10, AutoFunctionCalling.DEFAULT_MAX_ITERATIONS)
    }

    @Test
    fun `AutoFunctionCalling custom maxIterations respected`() {
        val afc = AutoFunctionCalling(maxIterations = 3)
        assertEquals(3, afc.maxIterations)
    }

    // ── Streaming AFC — single connector call guarantee ───────────────────

    @Test
    fun `executeStreaming — plugins enabled, no tool calls — exactly one connector invocation`() = runTest {
        // Connector returns text on first call (no tool calls).
        val connector = ScriptedConnector(InferenceResult(text = "Direct text response."))
        val kernel = CortexKernel.builder()
            .addConnector(connector)
            .addPlugin(weatherPlugin())
            .build()
        val afc = AutoFunctionCalling()
        val history = com.cortexswarm.cortexkernel.history.ChatHistory()
        history.addUserMessage("hi")
        val log = mutableListOf<com.cortexswarm.cortexkernel.planning.ToolCallRecord>()

        val chunks = afc.executeStreaming(
            history = history,
            connector = connector,
            plugins = kernel.plugins,
            outLog = log,
        ).toList()

        // Exactly one runCompletion call, zero runCompletionStreaming calls.
        assertEquals(1, connector.callCount)
        assertEquals(0, connector.streamingCallCount)
        // Stream emits text chunk + final sentinel.
        val textChunks = chunks.filter { !it.isFinal }
        assertTrue(textChunks.any { it.textDelta == "Direct text response." })
        assertTrue(chunks.last().isFinal)
    }

    @Test
    fun `executeStreaming — tool call then text — tool loop works, one streaming-safe path`() = runTest {
        val connector = ScriptedConnector(
            InferenceResult(toolCalls = listOf(ToolCall("c1", "Weather.getForecast", mapOf("city" to "Delhi")))),
            InferenceResult(text = "Delhi is Sunny."),
        )
        val kernel = CortexKernel.builder()
            .addConnector(connector)
            .addPlugin(weatherPlugin())
            .build()
        val afc = AutoFunctionCalling()
        val history = com.cortexswarm.cortexkernel.history.ChatHistory()
        history.addUserMessage("weather?")
        val log = mutableListOf<com.cortexswarm.cortexkernel.planning.ToolCallRecord>()

        val chunks = afc.executeStreaming(
            history = history,
            connector = connector,
            plugins = kernel.plugins,
            outLog = log,
        ).toList()

        // Two runCompletion calls (tool-call turn + text turn), zero runCompletionStreaming.
        assertEquals(2, connector.callCount)
        assertEquals(0, connector.streamingCallCount)
        assertEquals(1, log.size)
        assertTrue(chunks.last().isFinal)
    }

    @Test
    fun `executeStreaming — no plugins — delegates directly to connector streaming`() = runTest {
        val connector = ScriptedConnector(InferenceResult(text = "ignored"))
        val kernel = CortexKernel.builder().addConnector(connector).build()
        val agent = ChatCompletionAgent(kernel = kernel)

        val chunks = agent.invokeStreaming("hello").toList()

        // No AFC — agent goes directly to runCompletionStreaming via connector.
        assertTrue(chunks.isNotEmpty())
    }

    // ── Integration ───────────────────────────────────────────────────────

    @Test
    fun `kernel with plugin auto-calls Weather getForecast`() {
        val connector = ScriptedConnector(
            InferenceResult(toolCalls = listOf(ToolCall("id1", "Weather.getForecast", mapOf("city" to "Mumbai")))),
            InferenceResult(text = "The weather in Mumbai is Sunny, 30°C."),
        )
        val kernel = CortexKernel.builder()
            .addConnector(connector)
            .addPlugin(weatherPlugin())
            .build()
        val agent = ChatCompletionAgent(
            kernel = kernel,
            instructions = "You are a helpful weather assistant.",
        )

        val response = agent.invoke("What is the weather in Mumbai?")

        assertEquals("The weather in Mumbai is Sunny, 30°C.", response.text)
        assertEquals(1, response.toolCallLog.size)
        assertEquals("Weather.getForecast", response.toolCallLog[0].call.name)
        assertEquals("Mumbai", response.toolCallLog[0].call.arguments["city"])
        assertEquals("Sunny, 30°C in Mumbai", response.toolCallLog[0].result)
    }
}
