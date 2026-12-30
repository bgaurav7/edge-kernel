package io.github.bgaurav7.edgekernel

import io.github.bgaurav7.edgekernel.agents.AgentInvokeOptions
import io.github.bgaurav7.edgekernel.agents.ChatCompletionAgent
import io.github.bgaurav7.edgekernel.connectors.ChatCompletionConnector
import io.github.bgaurav7.edgekernel.connectors.ExecutionSettings
import io.github.bgaurav7.edgekernel.connectors.FinishReason
import io.github.bgaurav7.edgekernel.connectors.InferenceResult
import io.github.bgaurav7.edgekernel.connectors.ModelInfo
import io.github.bgaurav7.edgekernel.connectors.StreamChunk
import io.github.bgaurav7.edgekernel.connectors.StreamingListener
import io.github.bgaurav7.edgekernel.connectors.ToolCall
import io.github.bgaurav7.edgekernel.connectors.ToolCallChunk
import io.github.bgaurav7.edgekernel.connectors.defaultExecutionSettings
import io.github.bgaurav7.edgekernel.connectors.isFinal
import io.github.bgaurav7.edgekernel.connectors.makeInferenceResult
import io.github.bgaurav7.edgekernel.history.ChatHistory
import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.planning.AutoFunctionCalling
import io.github.bgaurav7.edgekernel.planning.ToolCallRecord
import io.github.bgaurav7.edgekernel.plugins.FunctionResult
import io.github.bgaurav7.edgekernel.plugins.KernelParameterMetadata
import io.github.bgaurav7.edgekernel.plugins.Plugin
import io.github.bgaurav7.edgekernel.plugins.PluginRegistry
import io.github.bgaurav7.edgekernel.plugins.kernelFunction
import io.github.bgaurav7.edgekernel.testing.CountingScriptedChatConnector
import io.github.bgaurav7.edgekernel.testing.ScriptedChatConnector
import io.github.bgaurav7.edgekernel.testing.StubChatCompletionConnector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class AutoFunctionCallingTest {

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

    private fun buildKernel(connector: ChatCompletionConnector, plugin: Plugin? = null): Kernel {
        val builder = Kernel.builder().withChatCompletion(connector)
        if (plugin != null) builder.withPlugin(plugin)
        return builder.build()
    }

    @Test
    fun `model requests function, result injected, final text returned`() {
        val connector = ScriptedChatConnector(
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
        val connector = ScriptedChatConnector(makeInferenceResult(text = "No tools needed."))
        val agent = ChatCompletionAgent(buildKernel(connector, weatherPlugin()))
        agent.invoke("Hello")
        assertEquals(1, connector.capturedSettings.single().tools.size)
        assertEquals("Weather.getForecast", connector.capturedSettings.single().tools.single().name)
    }

    @Test
    fun `no tool schemas sent when no plugins registered`() {
        val connector = ScriptedChatConnector(makeInferenceResult(text = "Hello!"))
        val agent = ChatCompletionAgent(buildKernel(connector))
        agent.invoke("Hello")
        assertTrue(connector.capturedSettings.single().tools.isEmpty())
    }

    @Test
    fun `toolCallLog empty when model returns text directly`() {
        val connector = ScriptedChatConnector(makeInferenceResult(text = "No tools needed."))
        val agent = ChatCompletionAgent(buildKernel(connector, weatherPlugin()))
        val response = agent.invoke("How are you?")
        assertTrue(response.toolCallLog.isEmpty())
        assertEquals("No tools needed.", response.text)
    }

    @Test
    fun `two sequential tool calls before final answer`() {
        val connector = ScriptedChatConnector(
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
        val connector = ScriptedChatConnector(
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
        val connector = ScriptedChatConnector(infiniteTool, infiniteTool)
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
    fun `an oversized tool result is capped with a marker`() {
        val big = "x".repeat(20_000)
        val plugin = Plugin.builder("Big", "big")
            .addFunction(kernelFunction(name = "blob", description = "big") { FunctionResult.Success(big) })
            .build()
        val connector = ScriptedChatConnector(
            makeInferenceResult("", toolCalls = listOf(ToolCall("c1", "Big.blob", emptyMap()))),
            makeInferenceResult(text = "done"),
        )
        val agent = ChatCompletionAgent(buildKernel(connector, plugin))

        val response = agent.invoke("go")

        val expected = "x".repeat(16_000) + " [truncated]"
        assertEquals(expected, response.toolCallLog.single().result)
        assertEquals(expected, agent.history.messages.first { it.toolResults.isNotEmpty() }.toolResults.single().result)
    }

    @Test
    fun `unknown function call recorded as error result and loop continues`() {
        val connector = ScriptedChatConnector(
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
        val connector = CountingScriptedChatConnector(makeInferenceResult(text = "Direct text response."))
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
        val connector = CountingScriptedChatConnector(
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
        val connector = object : StubChatCompletionConnector() {
            override fun runCompletion(
                messages: List<io.github.bgaurav7.edgekernel.connectors.ChatMessage>,
                settings: ExecutionSettings,
            ) = makeInferenceResult(text = "done")

            override fun runCompletionStreaming(
                messages: List<io.github.bgaurav7.edgekernel.connectors.ChatMessage>,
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
        val connector = ScriptedChatConnector(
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
        val connector = ScriptedChatConnector(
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
        val connector = ScriptedChatConnector(infiniteTool, infiniteTool, infiniteTool)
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
        val connector = object : StubChatCompletionConnector() {
            override fun runCompletion(
                messages: List<io.github.bgaurav7.edgekernel.connectors.ChatMessage>,
                settings: ExecutionSettings,
            ) = makeInferenceResult(text = deltas.joinToString(""))

            override fun runCompletionStreaming(
                messages: List<io.github.bgaurav7.edgekernel.connectors.ChatMessage>,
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
    fun `buildToolDefinitions populates enumValues`() {
        val plugin = Plugin.builder("Weather", "Weather data")
            .addFunction(
                kernelFunction(
                    name = "getForecast",
                    description = "Forecast",
                    parameters = listOf(
                        KernelParameterMetadata("unit", "Temperature unit", enumValues = listOf("C", "F")),
                    ),
                ) { FunctionResult.Success("ok") },
            )
            .build()
        val registry = PluginRegistry().apply { add(plugin) }
        val connector = ScriptedChatConnector(makeInferenceResult(text = "done"))
        AutoFunctionCalling().execute(ChatHistory(), connector, registry, defaultExecutionSettings())
        val tool = connector.capturedSettings.single().tools.single()
        assertEquals(listOf("C", "F"), tool.parameters.single().enumValues)
    }

    @Test
    fun `cancelling AFC mid-stream stops the connector and starts no second round-trip`() {
        runBlocking {
            val started = CompletableDeferred<StreamingListener>()
            val calls = AtomicInteger()
            val cancels = AtomicInteger()
            val connector = object : StubChatCompletionConnector() {
                override fun runCompletionStreaming(
                    messages: List<io.github.bgaurav7.edgekernel.connectors.ChatMessage>,
                    settings: ExecutionSettings,
                    listener: StreamingListener,
                ) {
                    calls.incrementAndGet()
                    started.complete(listener)
                }

                override fun fetchModelInfo(): ModelInfo = ModelInfo("afc-cancel", emptyMap())
                override fun fetchModelId(): String = "afc-cancel"
                override fun fetchAttributes(): Map<String, String> = emptyMap()
                override fun cancel() { cancels.incrementAndGet() }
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
            val listener = withTimeout(5_000) { started.await() }

            job.cancel()
            // A late tool call from the cancelled stream must not start another turn.
            listener.onChunk(StreamChunk("", 0, emptyMap()).apply { finishReason = FinishReason.TOOL_CALL })
            listener.onComplete(null)
            withTimeout(5_000) { job.join() }

            assertTrue(job.isCancelled)
            assertEquals(1, calls.get())
            assertEquals(1, cancels.get())
        }
    }
}
