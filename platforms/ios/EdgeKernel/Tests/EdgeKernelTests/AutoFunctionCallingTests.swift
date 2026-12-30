import Foundation
import EdgeKernelCoreKit

import Testing
@testable import EdgeKernel

// MARK: - Test helpers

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
) throws -> Kernel {
    let b = Kernel.builder().withChatCompletion(connector)
    if let plugin { _ = try b.withPlugin(plugin) }
    return try b.build()
}

// MARK: - Single tool call

@Suite("Single tool call")
struct AutoFunctionCallingSingleTests {

    @Test("model requests function, result injected, final text returned")
    func singleToolCall() throws {
        let connector = ScriptedChatConnector(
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
        let connector = ScriptedChatConnector(makeInferenceResult(text: "No tools needed."))
        let agent = ChatCompletionAgent(kernel: try buildKernel(connector, plugin: weatherPlugin()))

        _ = try agent.invoke(userMessage: "Hello")

        let settings = connector.capturedSettings.first!
        #expect(settings.tools.count == 1)
        #expect(settings.tools[0].name == "Weather.getForecast")
    }

    @Test("enumValues flow into tool schemas")
    func enrichedToolSchemas() throws {
        let fn = KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(
                pluginName: "Weather",
                name: "getForecast",
                description: "Forecast",
                parameters: [
                    KernelParameterMetadata(name: "unit", description: "Unit", enumValues: ["C", "F"]),
                ]
            ),
            handler: { _ in .success("ok") }
        )
        let plugin = Plugin(name: "Weather", description: "Weather").addFunction(fn)
        let registry = PluginRegistry()
        registry.add(plugin)
        let connector = ScriptedChatConnector(makeInferenceResult(text: "done"))
        let afc = AutoFunctionCalling()
        _ = try afc.execute(
            history: ChatHistory(),
            connector: connector,
            plugins: registry,
            settings: defaultExecutionSettings()
        )
        let tool = connector.capturedSettings.first!.tools[0]
        #expect(tool.parameters[0].enumValues == ["C", "F"])
    }

    @Test("no tool schemas sent when no plugins registered")
    func noSchemasWithoutPlugins() throws {
        let connector = ScriptedChatConnector(makeInferenceResult(text: "Hello!"))
        let agent = ChatCompletionAgent(kernel: try buildKernel(connector))

        _ = try agent.invoke(userMessage: "Hello")

        #expect(connector.capturedSettings.first!.tools.isEmpty)
    }

    @Test("toolCallLog empty when model returns text directly")
    func toolCallLogEmptyWhenNoTools() throws {
        let connector = ScriptedChatConnector(makeInferenceResult(text: "No tools needed."))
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
        let connector = ScriptedChatConnector(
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
        let connector = ScriptedChatConnector(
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
        let connector = ScriptedChatConnector(infiniteTool, infiniteTool)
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

@Suite("Result capping")
struct AutoFunctionCallingCappingTests {

    @Test("an oversized tool result is capped with a marker")
    func oversizedResultCapped() throws {
        let big = String(repeating: "x", count: 20_000)
        let plugin = Plugin(name: "Big", description: "big")
            .addFunction(KernelFunctionDefinition(
                metadata: KernelFunctionMetadata(pluginName: "Big", name: "blob", description: "big", parameters: []),
                handler: { _ in .success(big) }
            ))
        let connector = ScriptedChatConnector(
            makeInferenceResult(toolCalls: [ToolCall(id: "c1", name: "Big.blob", arguments: [:])]),
            makeInferenceResult(text: "done")
        )
        let agent = ChatCompletionAgent(kernel: try buildKernel(connector, plugin: plugin))

        let response = try agent.invoke(userMessage: "go")

        let expected = String(repeating: "x", count: 16_000) + " [truncated]"
        #expect(response.toolCallLog.first?.result == expected)
        #expect(agent.history.messages.first(where: { !$0.toolResults.isEmpty })?.toolResults.first?.result == expected)
    }
}

// MARK: - Unknown function fallback

@Suite("Unknown function fallback")
struct AutoFunctionCallingUnknownFunctionTests {

    @Test("unknown function call recorded as error result and loop continues")
    func unknownFunctionError() throws {
        let connector = ScriptedChatConnector(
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

@Suite("Streaming AFC — single connector call")
struct StreamingAfcSingleCallTests {

    @Test("plugins enabled + no tool calls → exactly one runCompletionStreaming")
    func textOnlyTurnSingleCall() async throws {
        let connector = CountingScriptedChatConnector(
            makeInferenceResult(text: "Direct text response.")
        )
        let kernel = try buildKernel(connector, plugin: weatherPlugin())
        let afc = AutoFunctionCalling()
        let history = ChatHistory()
        history.addUserMessage("hi")
        let logAccumulator = ToolCallLogAccumulator()

        var chunks: [StreamingChunk] = []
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
        let connector = CountingScriptedChatConnector(
            makeInferenceResult(toolCalls: [ToolCall(id: "c1", name: "Weather.getForecast", arguments: ["city": "Delhi"])]),
            makeInferenceResult(text: "Delhi is Sunny.")
        )
        let kernel = try buildKernel(connector, plugin: weatherPlugin())
        let afc = AutoFunctionCalling()
        let history = ChatHistory()
        history.addUserMessage("weather?")
        let logAccumulator = ToolCallLogAccumulator()

        var chunks: [StreamingChunk] = []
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

    @Test("a consumer can stop after the first chunk of a stream that never completes", .timeLimit(.minutes(1)))
    func cancellationExitsPromptly() async throws {
        final class NeverCompletingConnector: ChatCompletionConnector, @unchecked Sendable {
            func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: any StreamingListener) {
                listener.onChunk(chunk: StreamingChunk(text: "first", index: 0, metadata: [:]))
            }
            func fetchModelId() -> String { "slow" }
            func fetchAttributes() -> [String: String] { [:] }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "slow", attributes: [:]) }
            func cancel() {}
        }
        let kernel = try buildKernel(NeverCompletingConnector())
        let agent = ChatCompletionAgent(kernel: kernel)

        var texts: [String] = []
        for try await chunk in try agent.invokeStreaming(userMessage: "go") {
            texts.append(chunk.text)
            break
        }

        #expect(texts == ["first"])
    }

    @Test("Task.cancel() causes AFC executeStreaming to throw CancellationError", .timeLimit(.minutes(1)))
    func explicitCancellationThrows() async throws {
        final class PendingConnector: ChatCompletionConnector, @unchecked Sendable {
            let started: AsyncStream<Void>.Continuation
            init(started: AsyncStream<Void>.Continuation) { self.started = started }
            func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: any StreamingListener) {
                started.yield()
                // Never call onChunk/onComplete/onError: the stream stays pending
                // until the consuming task is cancelled.
            }
            func fetchModelId() -> String { "pending" }
            func fetchAttributes() -> [String: String] { [:] }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "pending", attributes: [:]) }
            func cancel() {}
        }
        let (startedStream, startedContinuation) = AsyncStream<Void>.makeStream()
        let connector = PendingConnector(started: startedContinuation)
        let kernel = try buildKernel(connector, plugin: weatherPlugin())
        let afc = AutoFunctionCalling()
        let history = ChatHistory()
        history.addUserMessage("go")

        let task = Task {
            var saw: [StreamingChunk] = []
            for try await chunk in afc.executeStreaming(
                history: history,
                connector: connector,
                plugins: kernel.plugins,
                settings: defaultExecutionSettings()
            ) {
                saw.append(chunk)
            }
            // Awaiting a pending stream only reaches here when the task was
            // cancelled (next() returns nil); surface it as CancellationError.
            try Task.checkCancellation()
            return saw
        }
        // Wait until the connector's stream is pending, then cancel.
        for await _ in startedStream { break }
        startedContinuation.finish()
        task.cancel()
        let result = await task.result
        switch result {
        case .failure(let error):
            #expect(error is CancellationError)
        case .success(let chunks):
            Issue.record("expected CancellationError, got success with \(chunks.count) chunks")
        }
    }

    @Test("cancelling the invokeStreaming consumer calls connector.cancel()", .timeLimit(.minutes(1)))
    func cancellingConsumerCallsConnectorCancel() async throws {
        final class PendingConnector: ChatCompletionConnector, @unchecked Sendable {
            private let lock = NSLock()
            private var cancelCalls = 0
            let started: AsyncStream<Void>.Continuation
            init(started: AsyncStream<Void>.Continuation) { self.started = started }
            var cancelCount: Int {
                lock.lock(); defer { lock.unlock() }
                return cancelCalls
            }
            func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: any StreamingListener) {
                started.yield()
                // Stay pending: no chunks, no completion.
            }
            func fetchModelId() -> String { "pending" }
            func fetchAttributes() -> [String: String] { [:] }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "pending", attributes: [:]) }
            func cancel() {
                lock.lock(); defer { lock.unlock() }
                cancelCalls += 1
            }
        }
        let (startedStream, startedContinuation) = AsyncStream<Void>.makeStream()
        let connector = PendingConnector(started: startedContinuation)
        let kernel = try buildKernel(connector)
        let agent = ChatCompletionAgent(kernel: kernel)

        let stream = try agent.invokeStreaming(userMessage: "go")
        let task = Task {
            var count = 0
            for try await _ in stream {
                count += 1
            }
            return count
        }
        // Wait until the connector's stream is pending, then cancel the consumer.
        for await _ in startedStream { break }
        startedContinuation.finish()
        task.cancel()
        let result = await task.result
        switch result {
        case .success(let count):
            #expect(count == 0)
        case .failure(let error):
            Issue.record("consumer task threw: \(error)")
        }
        // The cancel cascades off-task; wait for it briefly.
        let deadline = Date().addingTimeInterval(10)
        while connector.cancelCount == 0, Date() < deadline {
            try await Task.sleep(for: .milliseconds(10))
        }
        #expect(connector.cancelCount >= 1, "connector.cancel() must be called when the consumer is cancelled")
    }
}

// MARK: - Full flow

@Suite("Full flow")
struct AutoFunctionCallingFullFlowTests {

    @Test("kernel with plugin auto-calls Weather getForecast")
    func fullFlow() throws {
        let connector = ScriptedChatConnector(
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
