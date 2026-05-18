package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.agents.AgentInvokeOptions
import com.cortexswarm.cortexkernel.agents.ChatCompletionAgent
import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.connectors.FinishReason
import com.cortexswarm.cortexkernel.connectors.InferenceResult
import com.cortexswarm.cortexkernel.connectors.ModelInfo
import com.cortexswarm.cortexkernel.connectors.StreamChunk
import com.cortexswarm.cortexkernel.connectors.StreamingListener
import com.cortexswarm.cortexkernel.connectors.ToolCall
import com.cortexswarm.cortexkernel.connectors.ToolCallChunk
import com.cortexswarm.cortexkernel.connectors.defaultExecutionSettings
import com.cortexswarm.cortexkernel.connectors.isFinal
import com.cortexswarm.cortexkernel.connectors.makeInferenceResult
import com.cortexswarm.cortexkernel.history.ChatHistory
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.planning.AutoFunctionCalling
import com.cortexswarm.cortexkernel.planning.ToolCallRecord
import com.cortexswarm.cortexkernel.plugins.FunctionResult
import com.cortexswarm.cortexkernel.plugins.KernelParameterMetadata
import com.cortexswarm.cortexkernel.plugins.Plugin
import com.cortexswarm.cortexkernel.plugins.PluginRegistry
import com.cortexswarm.cortexkernel.plugins.kernelFunction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoFunctionCallingTest {

    private class ScriptedConnector(vararg val responses: InferenceResult) : ChatCompletionConnector {
        private var index = 0
        val capturedSettings = mutableListOf<ExecutionSettings>()
        var callCount = 0

        override fun runCompletion(messages: List<com.cortexswarm.cortexkernel.connectors.ChatMessage>, settings: ExecutionSettings): InferenceResult {
            capturedSettings.add(settings)
            callCount++
            return responses[index++]
        }

        override fun runCompletionStreaming(
            messages: List<com.cortexswarm.cortexkernel.connectors.ChatMessage>,
            settings: ExecutionSettings,
            listener: StreamingListener,
        ) {
            capturedSettings.add(settings)
            val result = responses[minOf(index, responses.size - 1)]
            index++
            callCount++
            var chunkIndex = 0
            if (result.text.isNotEmpty()) {
                listener.onChunk(StreamChunk(result.text, chunkIndex++, result.metadata))
            }
            result.toolCalls.forEachIndexed { i, call ->
                val chunk = StreamChunk("", chunkIndex++, emptyMap())
                chunk.toolCallChunk = ToolCallChunk(
                    i,
                    if (call.arguments.isEmpty()) "{}" else call.arguments.entries.joinToString(",", "{", "}") { "\"${it.key}\":\"${it.value}\"" },
                ).apply {
                    id = call.id
                    name = call.name
                }
                listener.onChunk(chunk)
            }
            val finish = StreamChunk("", chunkIndex, result.metadata)
            finish.finishReason = if (result.toolCalls.isEmpty()) result.finishReason else FinishReason.TOOL_CALL
            listener.onChunk(finish)
            listener.onComplete(null)
        }

        override fun fetchModelInfo(): ModelInfo = ModelInfo("scripted", emptyMap())
        override fun fetchModelId(): String = "scripted"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
        override fun cancel() {}
    }

    private class CountingScriptedConnector(vararg val responses: InferenceResult) : ChatCompletionConnector {
        var streamingCallCount = 0

        override fun runCompletion(
            messages: List<com.cortexswarm.cortexkernel.connectors.ChatMessage>,
            settings: ExecutionSettings,
        ): InferenceResult = responses.first()

        override fun runCompletionStreaming(
            messages: List<com.cortexswarm.cortexkernel.connectors.ChatMessage>,
            settings: ExecutionSettings,
            listener: StreamingListener,
        ) {
            val turnIndex = streamingCallCount++
            val result = responses[minOf(turnIndex, responses.size - 1)]
            var idx = 0
            if (result.text.isNotEmpty()) {
                listener.onChunk(StreamChunk(result.text, idx++, result.metadata))
            }
            result.toolCalls.forEachIndexed { i, call ->
                val chunk = StreamChunk("", idx++, emptyMap())
                chunk.toolCallChunk = ToolCallChunk(i, "{}").apply {
                    id = call.id
                    name = call.name
                }
                listener.onChunk(chunk)
            }
            val finish = StreamChunk("", idx, result.metadata)
            finish.finishReason = if (result.toolCalls.isEmpty()) FinishReason.STOP else FinishReason.TOOL_CALL
            listener.onChunk(finish)
            listener.onComplete(null)
        }

        override fun fetchModelInfo(): ModelInfo = ModelInfo("counting", emptyMap())
        override fun fetchModelId(): String = "counting"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
        override fun cancel() {}
    }

    private fun weatherPlugin(): Plugin = Plugin.builder("Weather", "Weather data")
        .addFunction(
            kernelFunction(
                name = "getForecast",
                description = "Returns weather for a city",
                parameters = listOf(KernelParameterMetadata("city", "City name")),
            ) { args -> FunctionResult.Success("Sunny, 30°C in ${args["city"] ?: "unknown"}") },
        )
        .build()

    private fun calcPlugin(): Plugin = Plugin.builder("Calc", "Simple arithmetic")
        .addFunction(
            kernelFunction(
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
            },
        )
        .build()

    private fun buildKernel(connector: ChatCompletionConnector, plugin: Plugin? = null): CortexKernel {
        val builder = CortexKernel.builder().withChatCompletion(connector)
        if (plugin != null) builder.withPlugin(plugin)
        return builder.build()
    }

    @Test
    fun `model requests function, result injected, final text returned`() {
        val connector = ScriptedConnector(
            makeInferenceResult("", toolCalls = listOf(ToolCall("c1", "Weather.getForecast", mapOf("city" to "Mumbai")))),
            makeInferenceResult(text = "It is Sunny, 30°C in Mumbai."),
        )
        val agent = ChatCompletionAgent(
            buildKernel(connector, weatherPlugin()),
            instructions = "You are a weather assistant.",
        )
        val response = agent.invoke("What is the weather in Mumbai?")
        assertEquals("It is Sunny, 30°C in Mumbai.", response.text)
        assertEquals(1, response.toolCallLog.size)
        assertEquals("Weather.getForecast", response.toolCallLog[0].call.name)
        assertEquals("Sunny, 30°C in Mumbai", response.toolCallLog[0].result)
    }

    @Test
    fun `tool schemas injected into ExecutionSettings when plugins registered`() {
        val connector = ScriptedConnector(makeInferenceResult(text = "No tools needed."))
        val agent = ChatCompletionAgent(buildKernel(connector, weatherPlugin()))
        agent.invoke("Hello")
        assertEquals(1, connector.capturedSettings.single().tools.size)
        assertEquals("Weather.getForecast", connector.capturedSettings.single().tools.single().name)
    }

    @Test
    fun `no tool schemas sent when no plugins registered`() {
        val connector = ScriptedConnector(makeInferenceResult(text = "Hello!"))
        val agent = ChatCompletionAgent(buildKernel(connector))
        agent.invoke("Hello")
        assertTrue(connector.capturedSettings.single().tools.isEmpty())
    }

    @Test
    fun `toolCallLog empty when model returns text directly`() {
        val connector = ScriptedConnector(makeInferenceResult(text = "No tools needed."))
        val agent = ChatCompletionAgent(buildKernel(connector, weatherPlugin()))
        val response = agent.invoke("How are you?")
        assertTrue(response.toolCallLog.isEmpty())
        assertEquals("No tools needed.", response.text)
    }

    @Test
    fun `two sequential tool calls before final answer`() {
        val connector = ScriptedConnector(
            makeInferenceResult("", toolCalls = listOf(ToolCall("c1", "Weather.getForecast", mapOf("city" to "Delhi")))),
            makeInferenceResult("", toolCalls = listOf(ToolCall("c2", "Weather.getForecast", mapOf("city" to "Bangalore")))),
            makeInferenceResult(text = "Delhi: Sunny; Bangalore: Cloudy."),
        )
        val agent = ChatCompletionAgent(buildKernel(connector, weatherPlugin()))
        val response = agent.invoke("Compare weather in Delhi and Bangalore.")
        assertEquals("Delhi: Sunny; Bangalore: Cloudy.", response.text)
        assertEquals(2, response.toolCallLog.size)
        assertEquals("Delhi", response.toolCallLog[0].call.arguments["city"])
        assertEquals(3, connector.callCount)
    }

    @Test
    fun `parallel tool calls — multiple calls in single turn`() {
        val connector = ScriptedConnector(
            makeInferenceResult(
                "",
                toolCalls = listOf(
                    ToolCall("c1", "Calc.add", mapOf("a" to "2", "b" to "3")),
                    ToolCall("c2", "Calc.add", mapOf("a" to "10", "b" to "20")),
                ),
            ),
            makeInferenceResult(text = "First sum is 5.0, second sum is 30.0."),
        )
        val agent = ChatCompletionAgent(buildKernel(connector, calcPlugin()))
        val response = agent.invoke("Add 2+3 and 10+20.")
        assertEquals(2, response.toolCallLog.size)
        assertEquals("5.0", response.toolCallLog[0].result)
        assertEquals("30.0", response.toolCallLog[1].result)
    }

    @Test
    fun `stops when max iterations reached`() {
        val infiniteTool = makeInferenceResult(
            "",
            toolCalls = listOf(ToolCall("cx", "Weather.getForecast", mapOf("city" to "X"))),
        )
        val connector = ScriptedConnector(infiniteTool, infiniteTool)
        val agent = ChatCompletionAgent(buildKernel(connector, weatherPlugin()))
        val response = agent.invoke(
            "Loop forever.",
            AgentInvokeOptions(maxToolIterations = 2),
        )
        assertTrue(response.text.contains("Maximum tool iterations"))
        assertTrue(response.text.contains("maxToolIterations"))
        assertEquals(2, response.toolCallLog.size)
        assertEquals(2, connector.callCount)
    }

    @Test
    fun `AutoFunctionCalling defaultMaxIterations is 10`() {
        assertEquals(10, AutoFunctionCalling.DEFAULT_MAX_ITERATIONS)
    }

    @Test
    fun `AutoFunctionCalling custom maxIterations respected`() {
        assertEquals(3, AutoFunctionCalling(maxIterations = 3).maxIterations)
    }

    @Test
    fun `unknown function call recorded as error result and loop continues`() {
        val connector = ScriptedConnector(
            makeInferenceResult("", toolCalls = listOf(ToolCall("c1", "Ghost.noSuchFn", emptyMap()))),
            makeInferenceResult(text = "I could not find that function."),
        )
        val agent = ChatCompletionAgent(buildKernel(connector, weatherPlugin()))
        val response = agent.invoke("Call a function that doesn't exist.")
        assertTrue(response.toolCallLog.single().result.startsWith("Error:"))
        assertEquals("I could not find that function.", response.text)
    }

    @Test
    fun `plugins enabled + no tool calls → exactly one runCompletionStreaming`() {
        runBlocking {
        val connector = CountingScriptedConnector(makeInferenceResult(text = "Direct text response."))
        val kernel = buildKernel(connector, weatherPlugin())
        val afc = AutoFunctionCalling()
        val history = ChatHistory().apply { addUserMessage("hi") }
        val log = mutableListOf<ToolCallRecord>()
        val chunks = afc.executeStreaming(history, connector, kernel.plugins, defaultExecutionSettings(), log).toList()
        assertEquals(1, connector.streamingCallCount)
        assertTrue(chunks.any { it.text == "Direct text response." })
        assertTrue(chunks.last().isFinal)
        }
    }

    @Test
    fun `plugins enabled + tool calls via streaming chunks → tool loop completes`() {
        runBlocking {
        val connector = CountingScriptedConnector(
            makeInferenceResult("", toolCalls = listOf(ToolCall("c1", "Weather.getForecast", mapOf("city" to "Delhi")))),
            makeInferenceResult(text = "Delhi is Sunny."),
        )
        val kernel = buildKernel(connector, weatherPlugin())
        val history = ChatHistory().apply { addUserMessage("weather?") }
        val log = mutableListOf<ToolCallRecord>()
        val chunks = AutoFunctionCalling().executeStreaming(
            history,
            connector,
            kernel.plugins,
            defaultExecutionSettings(),
            log,
        ).toList()
        assertEquals(2, connector.streamingCallCount)
        assertEquals(1, log.size)
        assertTrue(chunks.any { it.toolCallChunk != null })
        }
    }

    @Test
    fun `cancellation exits streaming AFC promptly`() {
        runBlocking {
        val connector = object : ChatCompletionConnector {
            override fun runCompletion(
                messages: List<com.cortexswarm.cortexkernel.connectors.ChatMessage>,
                settings: ExecutionSettings,
            ) = makeInferenceResult(text = "done")

            override fun runCompletionStreaming(
                messages: List<com.cortexswarm.cortexkernel.connectors.ChatMessage>,
                settings: ExecutionSettings,
                listener: StreamingListener,
            ) {
                listener.onChunk(StreamChunk("done", 0, emptyMap()))
                listener.onComplete(null)
            }

            override fun fetchModelInfo(): ModelInfo = ModelInfo("blocking", emptyMap())
            override fun fetchModelId(): String = "blocking"
            override fun fetchAttributes(): Map<String, String> = emptyMap()
            override fun cancel() {}
        }
        val job = async {
            AutoFunctionCalling().executeStreaming(
                ChatHistory().apply { addUserMessage("go") },
                connector,
                buildKernel(connector, weatherPlugin()).plugins,
                defaultExecutionSettings(),
            ).toList()
        }
        job.cancel()
        try {
            job.await()
        } catch (_: CancellationException) {
            // expected
        }
        }
    }

    @Test
    fun `full flow kernel with plugin auto-calls Weather getForecast`() {
        val connector = ScriptedConnector(
            makeInferenceResult("", toolCalls = listOf(ToolCall("id1", "Weather.getForecast", mapOf("city" to "Mumbai")))),
            makeInferenceResult(text = "The weather in Mumbai is Sunny, 30°C."),
        )
        val agent = ChatCompletionAgent(
            buildKernel(connector, weatherPlugin()),
            instructions = "You are a helpful weather assistant.",
        )
        val response = agent.invoke("What is the weather in Mumbai?")
        assertEquals("The weather in Mumbai is Sunny, 30°C.", response.text)
        assertEquals("Mumbai", response.toolCallLog.single().call.arguments["city"])
    }

    @Test
    fun `executes single tool call loop via AFC execute`() {
        val connector = ScriptedConnector(
            makeInferenceResult("", toolCalls = listOf(ToolCall("c1", "Weather.getForecast", mapOf("city" to "Mumbai")))),
            makeInferenceResult(text = "It is Sunny, 30°C in Mumbai.", finishReason = FinishReason.STOP),
        )
        val kernel = buildKernel(connector, weatherPlugin())
        val outcome = AutoFunctionCalling().execute(
            ChatHistory(),
            connector,
            kernel.plugins,
            defaultExecutionSettings(),
        )
        assertEquals("It is Sunny, 30°C in Mumbai.", outcome.text)
        assertEquals(1, outcome.toolCallLog.size)
    }

    @Test
    fun `stops when max iterations reached via AFC execute`() {
        val infiniteTool = makeInferenceResult(
            "",
            toolCalls = listOf(ToolCall("c1", "Loop.call", emptyMap())),
        )
        val connector = ScriptedConnector(infiniteTool, infiniteTool, infiniteTool)
        val plugins = PluginRegistry().apply {
            add(
                Plugin.builder("Loop")
                    .addFunction(kernelFunction("call") { FunctionResult.Success("again") })
                    .build(),
            )
        }
        val outcome = AutoFunctionCalling(maxIterations = 2).execute(
            ChatHistory(),
            connector,
            plugins,
            defaultExecutionSettings(),
        )
        assertEquals(2, outcome.iterationCount)
        assertTrue(outcome.text.contains("Maximum tool iterations"))
    }

    @Test
    fun `executeStreaming forwards chunks from channelFlow connector`() {
        runBlocking {
        val deltas = listOf("hello", " world")
        val connector = object : ChatCompletionConnector {
            override fun runCompletion(
                messages: List<com.cortexswarm.cortexkernel.connectors.ChatMessage>,
                settings: ExecutionSettings,
            ) = makeInferenceResult(text = deltas.joinToString(""))

            override fun runCompletionStreaming(
                messages: List<com.cortexswarm.cortexkernel.connectors.ChatMessage>,
                settings: ExecutionSettings,
                listener: StreamingListener,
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
            override fun cancel() {}
        }
        val plugins = PluginRegistry().apply {
            add(Plugin.builder("Echo").addFunction(kernelFunction("echo") { FunctionResult.Success("ok") }).build())
        }
        val collected = AutoFunctionCalling()
            .executeStreaming(ChatHistory(), connector, plugins, defaultExecutionSettings())
            .toList()
        assertEquals(deltas, collected.filter { !it.isFinal }.map { it.text })
        assertTrue(collected.last().isFinal)
        }
    }

    @Test
    fun `buildToolDefinitions populates enumValues and returnDescription`() {
        val plugin = Plugin.builder("Weather", "Weather data")
            .addFunction(
                kernelFunction(
                    name = "getForecast",
                    description = "Forecast",
                    parameters = listOf(
                        KernelParameterMetadata("unit", "Temperature unit", enumValues = listOf("C", "F")),
                    ),
                    returnDescription = "Current conditions string",
                ) { FunctionResult.Success("ok") },
            )
            .build()
        val registry = PluginRegistry().apply { add(plugin) }
        val connector = ScriptedConnector(makeInferenceResult(text = "done"))
        AutoFunctionCalling().execute(ChatHistory(), connector, registry, defaultExecutionSettings())
        val tool = connector.capturedSettings.single().tools.single()
        assertEquals(listOf("C", "F"), tool.parameters.single().enumValues)
        assertEquals("Current conditions string", tool.returnDescription)
    }

    @Test
    fun `ensureActive stops AFC before second connector round-trip when cancelled`() {
        runBlocking {
        var callCount = 0
        // Connector that always returns TOOL_CALL to drive more iterations.
        val connector = object : ChatCompletionConnector {
            override fun runCompletion(
                messages: List<com.cortexswarm.cortexkernel.connectors.ChatMessage>,
                settings: ExecutionSettings,
            ): InferenceResult {
                callCount++
                // First call triggers tool; subsequent returns text so loop ends
                return if (callCount == 1)
                    makeInferenceResult("", toolCalls = listOf(ToolCall("id1", "Weather.getForecast", mapOf("city" to "London"))))
                else
                    makeInferenceResult(text = "done")
            }

            override fun runCompletionStreaming(
                messages: List<com.cortexswarm.cortexkernel.connectors.ChatMessage>,
                settings: ExecutionSettings,
                listener: StreamingListener,
            ) {
                callCount++
                // Emit a TOOL_CALL finish chunk, then complete.
                val toolChunk = StreamChunk("", 0, emptyMap()).apply {
                    finishReason = FinishReason.TOOL_CALL
                }
                listener.onChunk(toolChunk)
                listener.onComplete(null)
            }

            override fun fetchModelInfo(): ModelInfo = ModelInfo("afc-cancel", emptyMap())
            override fun fetchModelId(): String = "afc-cancel"
            override fun fetchAttributes(): Map<String, String> = emptyMap()
            override fun cancel() {}
        }

        val history = ChatHistory().apply { addUserMessage("go") }
        val job = async {
            AutoFunctionCalling(maxIterations = 10).executeStreaming(
                history,
                connector,
                buildKernel(connector, weatherPlugin()).plugins,
                defaultExecutionSettings(),
            ).toList()
        }
        // Cancel immediately after starting — ensureActive() should fire before iteration 2.
        job.cancel()
        try { job.await() } catch (_: CancellationException) { /* expected */ }

        // Should have made at most 1 connector call (cancelled before second round-trip).
        assertTrue("Expected ≤1 connector calls before cancellation; got $callCount", callCount <= 1)
        }
    }
}
