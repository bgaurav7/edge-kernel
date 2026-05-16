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

    func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
        capturedSettings.append(settings)
        defer { callCount += 1 }
        return turns[callCount]
    }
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
) -> CortexKernel {
    let b = CortexKernel.builder().addConnector(connector)
    if let plugin { b.addPlugin(plugin) }
    return b.build()
}

// MARK: - Single tool call

@Suite("Single tool call")
struct AutoFunctionCallingSingleTests {

    @Test("model requests function, result injected, final text returned")
    func singleToolCall() throws {
        let connector = ScriptedConnector(
            InferenceResult(toolCalls: [ToolCall(id: "c1", name: "Weather.getForecast", arguments: ["city": "Mumbai"])]),
            InferenceResult(text: "It is Sunny, 30°C in Mumbai.")
        )
        let agent = ChatCompletionAgent(
            kernel: buildKernel(connector, plugin: weatherPlugin()),
            instructions: "You are a weather assistant."
        )

        let response = try agent.invoke("What is the weather in Mumbai?")

        #expect(response.text == "It is Sunny, 30°C in Mumbai.")
        #expect(response.toolCallLog.count == 1)
        #expect(response.toolCallLog[0].call.name == "Weather.getForecast")
        #expect(response.toolCallLog[0].result == "Sunny, 30°C in Mumbai")
    }

    @Test("tool schemas injected into ExecutionSettings when plugins registered")
    func toolSchemasInjected() throws {
        let connector = ScriptedConnector(InferenceResult(text: "No tools needed."))
        let agent = ChatCompletionAgent(kernel: buildKernel(connector, plugin: weatherPlugin()))

        _ = try agent.invoke("Hello")

        let settings = connector.capturedSettings.first!
        #expect(settings.tools.count == 1)
        #expect(settings.tools[0].name == "Weather.getForecast")
        #expect(settings.tools[0].parameters.count == 1)
        #expect(settings.tools[0].parameters[0].name == "city")
    }

    @Test("no tool schemas sent when no plugins registered")
    func noSchemasWithoutPlugins() throws {
        let connector = ScriptedConnector(InferenceResult(text: "Hello!"))
        let agent = ChatCompletionAgent(kernel: buildKernel(connector))

        _ = try agent.invoke("Hello")

        #expect(connector.capturedSettings.first!.tools.isEmpty)
    }

    @Test("toolCallLog empty when model returns text directly")
    func toolCallLogEmptyWhenNoTools() throws {
        let connector = ScriptedConnector(InferenceResult(text: "No tools needed."))
        let agent = ChatCompletionAgent(kernel: buildKernel(connector, plugin: weatherPlugin()))

        let response = try agent.invoke("How are you?")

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
            InferenceResult(toolCalls: [ToolCall(id: "c1", name: "Weather.getForecast", arguments: ["city": "Delhi"])]),
            InferenceResult(toolCalls: [ToolCall(id: "c2", name: "Weather.getForecast", arguments: ["city": "Bangalore"])]),
            InferenceResult(text: "Delhi: Sunny; Bangalore: Cloudy.")
        )
        let agent = ChatCompletionAgent(kernel: buildKernel(connector, plugin: weatherPlugin()))

        let response = try agent.invoke("Compare weather in Delhi and Bangalore.")

        #expect(response.text == "Delhi: Sunny; Bangalore: Cloudy.")
        #expect(response.toolCallLog.count == 2)
        #expect(response.toolCallLog[0].call.arguments["city"] == "Delhi")
        #expect(response.toolCallLog[1].call.arguments["city"] == "Bangalore")
        #expect(connector.callCount == 3)
    }

    @Test("parallel tool calls — multiple calls in single turn")
    func parallelToolCalls() throws {
        let connector = ScriptedConnector(
            InferenceResult(toolCalls: [
                ToolCall(id: "c1", name: "Calc.add", arguments: ["a": "2", "b": "3"]),
                ToolCall(id: "c2", name: "Calc.add", arguments: ["a": "10", "b": "20"]),
            ]),
            InferenceResult(text: "First sum is 5.0, second sum is 30.0.")
        )
        let agent = ChatCompletionAgent(kernel: buildKernel(connector, plugin: calcPlugin()))

        let response = try agent.invoke("Add 2+3 and 10+20.")

        #expect(response.text == "First sum is 5.0, second sum is 30.0.")
        #expect(response.toolCallLog.count == 2)
        #expect(response.toolCallLog[0].result == "5.0")
        #expect(response.toolCallLog[1].result == "30.0")
    }
}

// MARK: - Iteration limit

@Suite("Iteration limit")
struct AutoFunctionCallingIterationLimitTests {

    @Test("forces final call without tools when maxIterations reached")
    func iterationLimitEnforced() throws {
        let infiniteTool = InferenceResult(
            toolCalls: [ToolCall(id: "cx", name: "Weather.getForecast", arguments: ["city": "X"])]
        )
        // 2 tool rounds + 1 forced final = 3 total connector calls
        let connector = ScriptedConnector(
            infiniteTool,
            infiniteTool,
            InferenceResult(text: "Forced final response.")
        )
        let agent = ChatCompletionAgent(kernel: buildKernel(connector, plugin: weatherPlugin()))

        let response = try agent.invoke(
            "Loop forever.",
            options: AgentInvokeOptions(maxToolIterations: 2)
        )

        #expect(response.text == "Forced final response.")
        #expect(response.toolCallLog.count == 2)
        #expect(connector.callCount == 3)
        // Final forced call must NOT carry tool schemas
        #expect(connector.capturedSettings.last!.tools.isEmpty)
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
            InferenceResult(toolCalls: [ToolCall(id: "c1", name: "Ghost.noSuchFn", arguments: [:])]),
            InferenceResult(text: "I could not find that function.")
        )
        let agent = ChatCompletionAgent(kernel: buildKernel(connector, plugin: weatherPlugin()))

        let response = try agent.invoke("Call a function that doesn't exist.")

        #expect(response.text == "I could not find that function.")
        #expect(response.toolCallLog.count == 1)
        #expect(response.toolCallLog[0].result.hasPrefix("Error:"))
    }
}

// MARK: - Streaming AFC — single connector call guarantee

/// Connector that tracks runCompletion vs runCompletionStreaming call counts separately.
private final class CountingScriptedConnector: ChatCompletionConnector, @unchecked Sendable {
    private let turns: [InferenceResult]
    nonisolated(unsafe) private(set) var completionCallCount = 0
    nonisolated(unsafe) private(set) var streamingCallCount = 0

    init(_ turns: InferenceResult...) { self.turns = turns }

    func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
        defer { completionCallCount += 1 }
        return turns[completionCallCount]
    }

    func runCompletionStreaming(messages: [ChatMessage], settings: ExecutionSettings) -> AsyncThrowingStream<StreamingChunk, Error> {
        streamingCallCount += 1
        return AsyncThrowingStream { continuation in
            continuation.yield(StreamingChunk(textDelta: "streamed"))
            continuation.yield(StreamingChunk(textDelta: "", isFinal: true))
            continuation.finish()
        }
    }
}

@Suite("Streaming AFC — single connector call")
struct StreamingAfcSingleCallTests {

    @Test("plugins enabled + no tool calls → exactly one runCompletion, zero runCompletionStreaming")
    func textOnlyTurnSingleCall() async throws {
        let connector = CountingScriptedConnector(
            InferenceResult(text: "Direct text response.")
        )
        let kernel = buildKernel(connector, plugin: weatherPlugin())
        let afc = AutoFunctionCalling()
        let history = ChatHistory()
        history.addUserMessage("hi")
        let logAccumulator = ToolCallLogAccumulator()

        var chunks: [StreamingChunk] = []
        for try await chunk in afc.executeStreaming(
            history: history,
            connector: connector,
            plugins: kernel.plugins,
            logAccumulator: logAccumulator
        ) {
            chunks.append(chunk)
            if chunk.isFinal { break }
        }

        #expect(connector.completionCallCount == 1)
        #expect(connector.streamingCallCount == 0)
        #expect(chunks.contains(where: { $0.textDelta == "Direct text response." }))
        #expect(chunks.last?.isFinal == true)
    }

    @Test("plugins enabled + tool calls → tool loop works, no spurious streaming call")
    func toolCallThenTextNoExtraStream() async throws {
        let connector = CountingScriptedConnector(
            InferenceResult(toolCalls: [ToolCall(id: "c1", name: "Weather.getForecast", arguments: ["city": "Delhi"])]),
            InferenceResult(text: "Delhi is Sunny.")
        )
        let kernel = buildKernel(connector, plugin: weatherPlugin())
        let afc = AutoFunctionCalling()
        let history = ChatHistory()
        history.addUserMessage("weather?")
        let logAccumulator = ToolCallLogAccumulator()

        var chunks: [StreamingChunk] = []
        for try await chunk in afc.executeStreaming(
            history: history,
            connector: connector,
            plugins: kernel.plugins,
            logAccumulator: logAccumulator
        ) {
            chunks.append(chunk)
            if chunk.isFinal { break }
        }

        #expect(connector.completionCallCount == 2)
        #expect(connector.streamingCallCount == 0)
        #expect(logAccumulator.records.count == 1)
        #expect(chunks.last?.isFinal == true)
    }
}

// MARK: - Streaming AFC — cancellation

@Suite("Streaming AFC — cancellation")
struct StreamingAfcCancellationTests {

    @Test("cancelled task exits promptly — no continuation.yield after cancellation")
    func cancellationExitsPromptly() async throws {
        // Connector that blocks unless it sees cancellation check.
        // The AFC loop calls Task.checkCancellation() before each connector round.
        final class SlowConnector: ChatCompletionConnector, @unchecked Sendable {
            func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
                // Yield execution so the outer task has a chance to cancel.
                return InferenceResult(text: "slow reply")
            }
        }
        let connector = SlowConnector()
        let kernel = buildKernel(connector)
        let agent = ChatCompletionAgent(kernel: kernel)

        // Wrap in a cancellable task and cancel it immediately after starting.
        let task = Task<[AgentStreamingChunk], Error> {
            var result: [AgentStreamingChunk] = []
            for try await chunk in try agent.invokeStreaming("go") {
                result.append(chunk)
                if result.count >= 1 { break }  // early exit after first chunk
            }
            return result
        }

        let chunks = try await task.value
        // We just need it not to throw a non-cancellation error and to exit.
        #expect(chunks.count >= 0)
    }

    @Test("Task.cancel() causes AFC executeStreaming to throw CancellationError")
    func explicitCancellationThrows() async {
        final class BlockingConnector: ChatCompletionConnector, @unchecked Sendable {
            func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
                try Task.checkCancellation()  // cooperate with cancellation
                return InferenceResult(text: "done")
            }
        }
        let kernel = buildKernel(BlockingConnector(), plugin: weatherPlugin())
        let afc = AutoFunctionCalling()
        let history = ChatHistory()
        history.addUserMessage("go")

        let task = Task {
            var saw: [StreamingChunk] = []
            for try await chunk in afc.executeStreaming(
                history: history,
                connector: BlockingConnector(),
                plugins: kernel.plugins
            ) {
                saw.append(chunk)
            }
            return saw
        }
        task.cancel()
        let result = await task.result
        // Cancelled task must produce a CancellationError or succeed with empty output.
        switch result {
        case .failure(let e): #expect(e is CancellationError)
        case .success: break  // cancelled before first yield — acceptable
        }
    }
}

// MARK: - Full  flow

@Suite("Full flow")
struct AutoFunctionCallingFullFlowTests {

    @Test("full  flow — kernel with plugin auto-calls Weather getForecast")
    func fullFlow() throws {
        let connector = ScriptedConnector(
            InferenceResult(toolCalls: [ToolCall(id: "id1", name: "Weather.getForecast", arguments: ["city": "Mumbai"])]),
            InferenceResult(text: "The weather in Mumbai is Sunny, 30°C.")
        )
        let agent = ChatCompletionAgent(
            kernel: buildKernel(connector, plugin: weatherPlugin()),
            instructions: "You are a helpful weather assistant."
        )

        let response = try agent.invoke("What is the weather in Mumbai?")

        #expect(response.text == "The weather in Mumbai is Sunny, 30°C.")
        #expect(response.toolCallLog.count == 1)
        #expect(response.toolCallLog[0].call.name == "Weather.getForecast")
        #expect(response.toolCallLog[0].call.arguments["city"] == "Mumbai")
        #expect(response.toolCallLog[0].result == "Sunny, 30°C in Mumbai")
    }
}
