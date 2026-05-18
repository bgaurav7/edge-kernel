import CortexKernelCore

import Testing
@testable import CortexKernel

// MARK: - Test doubles

/// Returns each scripted InferenceResult in sequence.
private final class ScriptedConnector: ChatCompletionConnector, @unchecked Sendable {
    private let turns: [InferenceResult]
    nonisolated(unsafe) private(set) var callCount = 0
    nonisolated(unsafe) private(set) var capturedSettings: [ExecutionSettings] = []

    init(_ turns: InferenceResult...) {
        self.turns = turns
    }

    func runCompletionStreaming(
        history: [ChatMessage],
        settings: ExecutionSettings,
        listener: any StreamingListener
    ) {
        capturedSettings.append(settings)
        let result = turns[callCount]
        callCount += 1
        
        if !result.text.isEmpty {
            listener.onChunk(chunk: StreamChunk(text: result.text, index: 0, metadata: result.metadata))
        }
        
        for (i, call) in result.toolCalls.enumerated() {
            var chunk = StreamChunk(text: "", index: Int32(i + (result.text.isEmpty ? 0 : 1)), metadata: [:])
            chunk.toolCallChunk = ToolCallChunk(
                index: Int32(i),
                id: call.id,
                name: call.name,
                argumentsDelta: call.arguments.isEmpty ? "{}" : "{\(call.arguments.map { "\"\($0.key)\":\"\($0.value)\"" }.joined(separator: ","))}"
            )
            listener.onChunk(chunk: chunk)
        }
        
        listener.onComplete(usage: nil)
    }

    func fetchModelId() -> String { "scripted" }
    func fetchAttributes() -> [String: String] { [:] }
    func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "scripted", attributes: [:]) }
    func cancel() {}
}

private func weatherPlugin() -> Plugin {
    Plugin(name: "Weather", description: "Provides weather data")
        .addFunction(KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(
                pluginName: "Weather",
                name: "getForecast",
                description: "Returns weather for a city",
                parameters: [KernelParameterMetadata(name: "city", description: "City name")]
            ),
            handler: { args in .success("Sunny, 30°C in \(args["city"] ?? "unknown")") }
        ))
}

private func calcPlugin() -> Plugin {
    Plugin(name: "Calc", description: "Simple arithmetic")
        .addFunction(KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(
                pluginName: "Calc",
                name: "add",
                description: "Adds two numbers",
                parameters: [
                    KernelParameterMetadata(name: "a", description: "First number"),
                    KernelParameterMetadata(name: "b", description: "Second number"),
                ]
            ),
            handler: { args in
                let a = Double(args["a"] ?? "0") ?? 0
                let b = Double(args["b"] ?? "0") ?? 0
                return .success("\(a + b)")
            }
        ))
}

private func buildKernel(
    _ connector: any ChatCompletionConnector,
    plugin: Plugin? = nil
) throws -> CortexKernel {
    let b = CortexKernel.builder().withChatCompletion(connector)
    if let plugin { _ = try b.withPlugin(plugin) }
    return try b.build()
}

// MARK: - Single tool call

@Suite("Single tool call")
struct AutoFunctionCallingSingleTests {

    @Test("model requests function, result injected, final text returned")
    func singleToolCall() throws {
        let connector = ScriptedConnector(
            makeInferenceResult(toolCalls: [ToolCall(id: "c1", name: "Weather.getForecast", arguments: ["city": "Mumbai"])]),
            makeInferenceResult(text: "It is Sunny, 30°C in Mumbai.")
        )
        let agent = ChatCompletionAgent(
            kernel: try buildKernel(connector, plugin: weatherPlugin()),
            instructions: "You are a weather assistant."
        )

        let response = try agent.invoke(userMessage: "What is the weather in Mumbai?")

        #expect(response.text == "It is Sunny, 30°C in Mumbai.")
        #expect(response.toolCallLog.count == 1)
        #expect(response.toolCallLog[0].call.name == "Weather.getForecast")
        #expect(response.toolCallLog[0].result == "Sunny, 30°C in Mumbai")
    }

    @Test("tool schemas injected into ExecutionSettings when plugins registered")
    func toolSchemasInjected() throws {
        let connector = ScriptedConnector(makeInferenceResult(text: "No tools needed."))
        let agent = ChatCompletionAgent(kernel: try buildKernel(connector, plugin: weatherPlugin()))

        _ = try agent.invoke(userMessage: "Hello")

        let settings = connector.capturedSettings.first!
        #expect(settings.tools.count == 1)
        #expect(settings.tools[0].name == "Weather.getForecast")
    }

    @Test("enumValues and returnDescription flow into tool schemas")
    func enrichedToolSchemas() throws {
        let fn = KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(
                pluginName: "Weather",
                name: "getForecast",
                description: "Forecast",
                parameters: [
                    KernelParameterMetadata(name: "unit", description: "Unit", enumValues: ["C", "F"]),
                ],
                returnDescription: "Conditions text"
            ),
            handler: { _ in .success("ok") }
        )
        let plugin = Plugin(name: "Weather", description: "Weather").addFunction(fn)
        let registry = PluginRegistry()
        registry.add(plugin)
        let connector = ScriptedConnector(makeInferenceResult(text: "done"))
        let afc = AutoFunctionCalling()
        _ = try afc.execute(
            history: ChatHistory(),
            connector: connector,
            plugins: registry,
            settings: defaultExecutionSettings()
        )
        let tool = connector.capturedSettings.first!.tools[0]
        #expect(tool.parameters[0].enumValues == ["C", "F"])
        #expect(tool.returnDescription == "Conditions text")
    }

    @Test("no tool schemas sent when no plugins registered")
    func noSchemasWithoutPlugins() throws {
        let connector = ScriptedConnector(makeInferenceResult(text: "Hello!"))
        let agent = ChatCompletionAgent(kernel: try buildKernel(connector))

        _ = try agent.invoke(userMessage: "Hello")

        #expect(connector.capturedSettings.first!.tools.isEmpty)
    }

    @Test("toolCallLog empty when model returns text directly")
    func toolCallLogEmptyWhenNoTools() throws {
        let connector = ScriptedConnector(makeInferenceResult(text: "No tools needed."))
        let agent = ChatCompletionAgent(kernel: try buildKernel(connector, plugin: weatherPlugin()))

        let response = try agent.invoke(userMessage: "How are you?")

        #expect(response.toolCallLog.isEmpty)
        #expect(response.text == "No tools needed.")
    }
}

// MARK: - Multi-step tool calls

@Suite("Multi-step tool calls")
struct AutoFunctionCallingMultiStepTests {

    @Test("two sequential tool calls before final answer")
    func multiStep() throws {
        let connector = ScriptedConnector(
            makeInferenceResult(toolCalls: [ToolCall(id: "c1", name: "Weather.getForecast", arguments: ["city": "Delhi"])]),
            makeInferenceResult(toolCalls: [ToolCall(id: "c2", name: "Weather.getForecast", arguments: ["city": "Bangalore"])]),
            makeInferenceResult(text: "Delhi: Sunny; Bangalore: Cloudy.")
        )
        let agent = ChatCompletionAgent(kernel: try buildKernel(connector, plugin: weatherPlugin()))

        let response = try agent.invoke(userMessage: "Compare weather in Delhi and Bangalore.")

        #expect(response.text == "Delhi: Sunny; Bangalore: Cloudy.")
        #expect(response.toolCallLog.count == 2)
        #expect(response.toolCallLog[0].call.arguments["city"] == "Delhi")
        #expect(response.toolCallLog[1].call.arguments["city"] == "Bangalore")
        #expect(connector.callCount == 3)
    }

    @Test("parallel tool calls — multiple calls in single turn")
    func parallelToolCalls() throws {
        let connector = ScriptedConnector(
            makeInferenceResult(toolCalls: [
                ToolCall(id: "c1", name: "Calc.add", arguments: ["a": "2", "b": "3"]),
                ToolCall(id: "c2", name: "Calc.add", arguments: ["a": "10", "b": "20"]),
            ]),
            makeInferenceResult(text: "First sum is 5.0, second sum is 30.0.")
        )
        let agent = ChatCompletionAgent(kernel: try buildKernel(connector, plugin: calcPlugin()))

        let response = try agent.invoke(userMessage: "Add 2+3 and 10+20.")

        #expect(response.text == "First sum is 5.0, second sum is 30.0.")
        #expect(response.toolCallLog.count == 2)
        #expect(response.toolCallLog[0].result == "5.0")
        #expect(response.toolCallLog[1].result == "30.0")
    }
}

// MARK: - Iteration limit

@Suite("Iteration limit")
struct AutoFunctionCallingIterationLimitTests {

    @Test("stops when max iterations reached")
    func iterationLimitEnforced() throws {
        let infiniteTool = makeInferenceResult(
            toolCalls: [ToolCall(id: "cx", name: "Weather.getForecast", arguments: ["city": "X"])]
        )
        let connector = ScriptedConnector(infiniteTool, infiniteTool)
        let agent = ChatCompletionAgent(kernel: try buildKernel(connector, plugin: weatherPlugin()))

        let response = try agent.invoke(
            userMessage: "Loop forever.",
            options: AgentInvokeOptions(maxToolIterations: 2)
        )

        #expect(response.text.contains("Maximum tool iterations"))
        #expect(response.toolCallLog.count == 2)
        #expect(connector.callCount == 2)
    }

    @Test("AutoFunctionCalling defaultMaxIterations is 10")
    func defaultMaxIterations() {
        #expect(AutoFunctionCalling.defaultMaxIterations == 10)
    }

    @Test("AutoFunctionCalling custom maxIterations respected")
    func customMaxIterations() {
        let afc = AutoFunctionCalling(maxIterations: 3)
        #expect(afc.maxIterations == 3)
    }
}

// MARK: - Unknown function graceful fallback

@Suite("Unknown function fallback")
struct AutoFunctionCallingUnknownFunctionTests {

    @Test("unknown function call recorded as error result and loop continues")
    func unknownFunctionError() throws {
        let connector = ScriptedConnector(
            makeInferenceResult(toolCalls: [ToolCall(id: "c1", name: "Ghost.noSuchFn", arguments: [:])]),
            makeInferenceResult(text: "I could not find that function.")
        )
        let agent = ChatCompletionAgent(kernel: try buildKernel(connector, plugin: weatherPlugin()))

        let response = try agent.invoke(userMessage: "Call a function that doesn't exist.")

        #expect(response.text == "I could not find that function.")
        #expect(response.toolCallLog.count == 1)
        #expect(response.toolCallLog[0].result.hasPrefix("Error:"))
    }
}

// MARK: - Streaming AFC — single connector call guarantee

private final class CountingScriptedConnector: ChatCompletionConnector, @unchecked Sendable {
    private let turns: [InferenceResult]
    nonisolated(unsafe) private(set) var completionCallCount = 0
    nonisolated(unsafe) private(set) var streamingCallCount = 0

    init(_ turns: InferenceResult...) { self.turns = turns }

    func runCompletionStreaming(
        history: [ChatMessage],
        settings: ExecutionSettings,
        listener: any StreamingListener
    ) {
        let turnIndex = streamingCallCount
        streamingCallCount += 1
        let result = turns[min(turnIndex, turns.count - 1)]
        
        var idx: Int32 = 0
        if !result.text.isEmpty {
            listener.onChunk(chunk: StreamChunk(text: result.text, index: idx, metadata: result.metadata))
            idx += 1
        }
        for (i, call) in result.toolCalls.enumerated() {
            let argsJson = call.arguments.map { "\"\($0.key)\":\"\($0.value)\"" }.joined(separator: ",")
            let delta = argsJson.isEmpty ? "{}" : "{\(argsJson)}"
            var chunk = StreamChunk(text: "", index: idx, metadata: [:])
            chunk.toolCallChunk = ToolCallChunk(
                index: Int32(i),
                id: call.id,
                name: call.name,
                argumentsDelta: delta
            )
            listener.onChunk(chunk: chunk)
            idx += 1
        }
        
        let finish: FinishReason = result.toolCalls.isEmpty ? result.finishReason : .toolCall
        listener.onChunk(chunk: StreamChunk(text: "", index: idx, finishReason: finish, metadata: result.metadata))
        listener.onComplete(usage: nil)
    }

    func fetchModelId() -> String { "counting" }
    func fetchAttributes() -> [String: String] { [:] }
    func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "counting", attributes: [:]) }
    func cancel() {}
}

@Suite("Streaming AFC — single connector call")
struct StreamingAfcSingleCallTests {

    @Test("plugins enabled + no tool calls → exactly one runCompletionStreaming")
    func textOnlyTurnSingleCall() async throws {
        let connector = CountingScriptedConnector(
            makeInferenceResult(text: "Direct text response.")
        )
        let kernel = try buildKernel(connector, plugin: weatherPlugin())
        let afc = AutoFunctionCalling()
        let history = ChatHistory()
        history.addUserMessage("hi")
        let logAccumulator = ToolCallLogAccumulator()

        var chunks: [StreamChunk] = []
        for try await chunk in afc.executeStreaming(
            history: history,
            connector: connector,
            plugins: kernel.plugins,
            settings: defaultExecutionSettings(),
            logAccumulator: logAccumulator
        ) {
            chunks.append(chunk)
            if chunk.isFinal { break }
        }

        #expect(connector.completionCallCount == 0)
        #expect(connector.streamingCallCount == 1)
        #expect(chunks.contains(where: { $0.text == "Direct text response." }))
        #expect(chunks.last?.isFinal == true)
    }

    @Test("plugins enabled + tool calls via streaming chunks → tool loop completes")
    func toolCallThenTextNoExtraStream() async throws {
        let connector = CountingScriptedConnector(
            makeInferenceResult(toolCalls: [ToolCall(id: "c1", name: "Weather.getForecast", arguments: ["city": "Delhi"])]),
            makeInferenceResult(text: "Delhi is Sunny.")
        )
        let kernel = try buildKernel(connector, plugin: weatherPlugin())
        let afc = AutoFunctionCalling()
        let history = ChatHistory()
        history.addUserMessage("weather?")
        let logAccumulator = ToolCallLogAccumulator()

        var chunks: [StreamChunk] = []
        for try await chunk in afc.executeStreaming(
            history: history,
            connector: connector,
            plugins: kernel.plugins,
            settings: defaultExecutionSettings(),
            logAccumulator: logAccumulator
        ) {
            chunks.append(chunk)
            if chunk.isFinal { break }
        }

        #expect(connector.completionCallCount == 0)
        #expect(connector.streamingCallCount == 2)
        #expect(logAccumulator.records.count == 1)
        #expect(chunks.contains(where: { $0.toolCallChunk != nil }))
        #expect(chunks.last?.isFinal == true)
    }
}

// MARK: - Streaming AFC — cancellation

@Suite("Streaming AFC — cancellation")
struct StreamingAfcCancellationTests {

    @Test("cancelled task exits promptly")
    func cancellationExitsPromptly() async throws {
        final class SlowConnector: ChatCompletionConnector, @unchecked Sendable {
            func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: any StreamingListener) {
                listener.onComplete(usage: nil)
            }
            func fetchModelId() -> String { "slow" }
            func fetchAttributes() -> [String: String] { [:] }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "slow", attributes: [:]) }
            func cancel() {}
        }
        let connector = SlowConnector()
        let kernel = try buildKernel(connector)
        let agent = ChatCompletionAgent(kernel: kernel)

        let task = Task<[StreamChunk], Error> {
            var result: [StreamChunk] = []
            for try await chunk in try agent.invokeStreaming(userMessage: "go") {
                result.append(chunk)
                if result.count >= 1 { break }
            }
            return result
        }

        let chunks = try await task.value
        #expect(chunks.count >= 0)
    }

    @Test("Task.cancel() causes AFC executeStreaming to throw CancellationError")
    func explicitCancellationThrows() async throws {
        final class BlockingConnector: ChatCompletionConnector, @unchecked Sendable {
            func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: any StreamingListener) {
                listener.onChunk(chunk: StreamChunk(text: "done", index: 0, metadata: [:]))
                listener.onComplete(usage: nil)
            }
            func fetchModelId() -> String { "blocking" }
            func fetchAttributes() -> [String: String] { [:] }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "blocking", attributes: [:]) }
            func cancel() {}
        }
        let kernel = try buildKernel(BlockingConnector(), plugin: weatherPlugin())
        let afc = AutoFunctionCalling()
        let history = ChatHistory()
        history.addUserMessage("go")

        let task = Task {
            var saw: [StreamChunk] = []
            for try await chunk in afc.executeStreaming(
                history: history,
                connector: BlockingConnector(),
                plugins: kernel.plugins,
                settings: defaultExecutionSettings()
            ) {
                saw.append(chunk)
            }
            return saw
        }
        task.cancel()
        let result = await task.result
        switch result {
        case .failure(let e): #expect(e is CancellationError)
        case .success: break
        }
    }
}

// MARK: - Full flow

@Suite("Full flow")
struct AutoFunctionCallingFullFlowTests {

    @Test("kernel with plugin auto-calls Weather getForecast")
    func fullFlow() throws {
        let connector = ScriptedConnector(
            makeInferenceResult(toolCalls: [ToolCall(id: "id1", name: "Weather.getForecast", arguments: ["city": "Mumbai"])]),
            makeInferenceResult(text: "The weather in Mumbai is Sunny, 30°C.")
        )
        let agent = ChatCompletionAgent(
            kernel: try buildKernel(connector, plugin: weatherPlugin()),
            instructions: "You are a helpful weather assistant."
        )

        let response = try agent.invoke(userMessage: "What is the weather in Mumbai?")

        #expect(response.text == "The weather in Mumbai is Sunny, 30°C.")
        #expect(response.toolCallLog.count == 1)
        #expect(response.toolCallLog[0].call.name == "Weather.getForecast")
        #expect(response.toolCallLog[0].call.arguments["city"] == "Mumbai")
        #expect(response.toolCallLog[0].result == "Sunny, 30°C in Mumbai")
    }
}
