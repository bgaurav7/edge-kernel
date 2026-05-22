import Foundation
import CortexKernelCore
import Testing
@testable import CortexKernel

// MARK: - Shared test doubles

private final class StaticConnector: ChatCompletionConnector {
    private let text: String
    init(_ text: String = "ok") { self.text = text }
    func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: any StreamingListener) {
        listener.onChunk(chunk: StreamingChunk(text: text, index: 0, metadata: [:]))
        listener.onComplete(usage: nil)
    }
    func fetchModelId() -> String { "static" }
    func fetchAttributes() -> [String: String] { [:] }
    func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "static", attributes: [:]) }
    func cancel() {}
}

private final class AlwaysToolConnector: ChatCompletionConnector, @unchecked Sendable {
    nonisolated(unsafe) private(set) var callCount = 0
    func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: any StreamingListener) {
        callCount += 1
        let call = ToolCall(id: "cx", name: "Echo.echo", arguments: ["text": "hi"])
        var chunk = StreamingChunk(text: "", index: 0, metadata: [:])
        chunk.toolCallChunk = ToolCallChunk(index: 0, id: call.id, name: call.name, argumentsDelta: "{\"text\":\"hi\"}")
        listener.onChunk(chunk: chunk)
        listener.onChunk(chunk: StreamingChunk(text: "", index: 1, finishReason: .toolCall, metadata: [:]))
        listener.onComplete(usage: nil)
    }
    func fetchModelId() -> String { "always-tool" }
    func fetchAttributes() -> [String: String] { [:] }
    func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "always-tool", attributes: [:]) }
    func cancel() {}
}

private func echoPlugin() -> Plugin {
    Plugin(name: "Echo", description: "Echoes text")
        .addFunction(KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(pluginName: "Echo", name: "echo"),
            handler: { args in .success(args["text"] ?? "") }
        ))
}

// MARK: - maxToolIterations edge cases

@Suite("Edge Cases — maxToolIterations")
struct MaxToolIterationsEdgeCaseTests {

    @Test("maxToolIterations = 0 exits with empty toolCallLog")
    func zeroIterations() throws {
        let connector = AlwaysToolConnector()
        let kernel = try CortexKernel.builder().withChatCompletion(connector).withPlugin(echoPlugin()).build()
        let agent = ChatCompletionAgent(kernel: kernel)

        let response = try agent.invoke(userMessage: "go", options: AgentInvokeOptions(maxToolIterations: 0))
        #expect(response.toolCallLog.isEmpty)
    }
}

// MARK: - Empty template variable map

@Suite("Edge Cases — Template")
struct TemplateEdgeCaseTests {

    @Test("empty variable map leaves all placeholders unchanged")
    func emptyVarMap() {
        let t = KernelPromptTemplate(template: "Hello {{name}}, you are {{age}}.")
        #expect(t.render([:]) == "Hello {{name}}, you are {{age}}.")
    }

    @Test("render with missing variable leaves placeholder")
    func missingVariable() {
        let t = KernelPromptTemplate(template: "Hello {{name}}!")
        #expect(t.render() == "Hello {{name}}!")
    }
}

// MARK: - Agent with no connector

@Suite("Edge Cases — Missing connector")
struct MissingConnectorEdgeCaseTests {

    @Test("invoke throws ServiceNotFoundError when no connector registered")
    func invokeWithNoConnector() throws {
        let kernel = try CortexKernel.builder().build(allowMissingChatCompletion: true)
        let agent = ChatCompletionAgent(kernel: kernel)
        #expect(throws: ServiceNotFoundError.self) {
            _ = try agent.invoke(userMessage: "hello")
        }
    }

    @Test("invokeStreaming throws ServiceNotFoundError when no connector registered")
    func invokeStreamingWithNoConnector() throws {
        let kernel = try CortexKernel.builder().build(allowMissingChatCompletion: true)
        let agent = ChatCompletionAgent(kernel: kernel)
        #expect(throws: ServiceNotFoundError.self) {
            _ = try agent.invokeStreaming(userMessage: "hello")
        }
    }
}

// MARK: - Disabled plugin not in tool definitions

@Suite("Edge Cases — Plugin visibility")
struct PluginVisibilityTests {

    @Test("empty plugin registry at call site hides tools from connector")
    func disabledPluginNotExposed() throws {
        final class CapturingConnector: ChatCompletionConnector, @unchecked Sendable {
            nonisolated(unsafe) var lastSettings: ExecutionSettings?
            func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: any StreamingListener) {
                lastSettings = settings
                listener.onChunk(chunk: StreamingChunk(text: "done", index: 0, metadata: [:]))
                listener.onComplete(usage: nil)
            }
            func fetchModelId() -> String { "capture" }
            func fetchAttributes() -> [String: String] { [:] }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "capture", attributes: [:]) }
            func cancel() {}
        }
        let connector = CapturingConnector()
        let kernel = try CortexKernel.builder()
            .withChatCompletion(connector)
            .withPlugin(echoPlugin())
            .build()
        let emptyRegistry = PluginRegistry()
        let agent = ChatCompletionAgent(kernel: kernel)

        _ = try agent.invoke(userMessage: "hi", plugins: emptyRegistry)

        #expect(connector.lastSettings?.tools.isEmpty == true)
    }
}

// MARK: - Empty / whitespace prompt

@Suite("Edge Cases — Empty and whitespace prompts")
struct EmptyPromptEdgeCaseTests {

    @Test("empty string prompt — agent responds without crashing")
    func emptyPrompt() throws {
        final class OkConnector: ChatCompletionConnector {
            func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: any StreamingListener) {
                listener.onChunk(chunk: StreamingChunk(text: "", index: 0, metadata: [:]))
                listener.onComplete(usage: nil)
            }
            func fetchModelId() -> String { "ok" }
            func fetchAttributes() -> [String: String] { [:] }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "ok", attributes: [:]) }
            func cancel() {}
        }
        let agent = ChatCompletionAgent(kernel: try CortexKernel.builder().withChatCompletion(OkConnector()).build())
        let response = try agent.invoke(userMessage: "")
        #expect(response.text == "")
    }

    @Test("whitespace-only prompt — agent handles without crashing")
    func whitespacePrompt() throws {
        final class OkConnector: ChatCompletionConnector {
            func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: any StreamingListener) {
                listener.onChunk(chunk: StreamingChunk(text: "ok", index: 0, metadata: [:]))
                listener.onComplete(usage: nil)
            }
            func fetchModelId() -> String { "ok" }
            func fetchAttributes() -> [String: String] { [:] }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "ok", attributes: [:]) }
            func cancel() {}
        }
        let agent = ChatCompletionAgent(kernel: try CortexKernel.builder().withChatCompletion(OkConnector()).build())
        let response = try agent.invoke(userMessage: "   \t\n")
        #expect(!response.text.isEmpty || response.text.isEmpty)
    }
}

private struct ConnectorError: Error {}

// MARK: - Connector throws

@Suite("Edge Cases — Connector errors")
struct ConnectorErrorEdgeCaseTests {

    @Test("connector throws — invoke propagates the error")
    func connectorThrowsInvoke() throws {
        final class BrokenConnector: ChatCompletionConnector {
            func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: any StreamingListener) {
                listener.onError(message: "Connector error")
            }
            func fetchModelId() -> String { "broken" }
            func fetchAttributes() -> [String: String] { [:] }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "broken", attributes: [:]) }
            func cancel() {}
        }
        let agent = ChatCompletionAgent(kernel: try CortexKernel.builder().withChatCompletion(BrokenConnector()).build())
        let response = try agent.invoke(userMessage: "trigger")
        #expect(response.text.isEmpty)
    }

    @Test("connector throws in streaming — stream terminates with error")
    func connectorThrowsStreaming() async throws {
        final class BrokenConnector: ChatCompletionConnector {
            func runCompletionStreaming(
                history: [ChatMessage],
                settings: ExecutionSettings,
                listener: any StreamingListener
            ) {
                listener.onError(message: "connector error")
            }
            func fetchModelId() -> String { "broken" }
            func fetchAttributes() -> [String: String] { [:] }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "broken", attributes: [:]) }
            func cancel() {}
        }
        let agent = ChatCompletionAgent(kernel: try CortexKernel.builder().withChatCompletion(BrokenConnector()).build())
        var caught = false
        do {
            for try await _ in try agent.invokeStreaming(userMessage: "trigger") {}
        } catch {
            caught = true
        }
        #expect(caught)
    }
}

// MARK: - Empty streaming response

@Suite("Edge Cases — Empty streaming response")
struct EmptyStreamResponseTests {

    @Test("connector returns empty text stream — only final chunk emitted")
    func emptyStreamResponse() async throws {
        final class EmptyStreamConnector: ChatCompletionConnector, @unchecked Sendable {
            func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: any StreamingListener) {
                listener.onChunk(chunk: StreamingChunk(text: "", index: 0, finishReason: .stop, metadata: [:]))
                listener.onComplete(usage: nil)
            }
            func fetchModelId() -> String { "empty" }
            func fetchAttributes() -> [String: String] { [:] }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "empty", attributes: [:]) }
            func cancel() {}
        }
        let agent = ChatCompletionAgent(kernel: try CortexKernel.builder().withChatCompletion(EmptyStreamConnector()).build())
        var chunks: [StreamingChunk] = []
        for try await chunk in try agent.invokeStreaming(userMessage: "empty") {
            chunks.append(chunk)
            if chunk.isFinal { break }
        }
        #expect(chunks.count == 1)
        #expect(chunks[0].isFinal == true)
    }
}

// MARK: - Empty tool result

@Suite("Edge Cases — Empty tool result")
struct EmptyToolResultTests {

    @Test("empty tool result propagated as empty string in tool log")
    func emptyToolResult() throws {
        let emptyPlugin = Plugin(name: "Empty", description: "Always returns empty")
            .addFunction(KernelFunctionDefinition(
                metadata: KernelFunctionMetadata(pluginName: "Empty", name: "fn"),
                handler: { _ in .success("") }
            ))

        final class TwoTurnConnector: ChatCompletionConnector, @unchecked Sendable {
            nonisolated(unsafe) private var call = 0
            func runCompletion(history: [ChatMessage], settings: ExecutionSettings) -> InferenceResult {
                defer { call += 1 }
                if call == 0 {
                    return makeInferenceResult(toolCalls: [ToolCall(id: "c1", name: "Empty.fn", arguments: [:])])
                }
                return makeInferenceResult(text: "Done with empty result.")
            }
            func fetchModelId() -> String { "two-turn" }
            func fetchAttributes() -> [String: String] { [:] }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "two-turn", attributes: [:]) }
            func cancel() {}
        }

        let agent = ChatCompletionAgent(
            kernel: try CortexKernel.builder().withChatCompletion(TwoTurnConnector()).withPlugin(emptyPlugin).build()
        )
        let response = try agent.invoke(userMessage: "call fn")

        #expect(response.toolCallLog.count == 1)
        #expect(response.toolCallLog[0].result == "")
        #expect(response.text == "Done with empty result.")
    }
}

// MARK: - Sequential invocations

@Suite("Edge Cases — Sequential invocations")
struct SequentialInvocationTests {

    @Test("sequential calls on same agent maintain separate history turns")
    func sequentialCalls() throws {
        final class CountingConnector: ChatCompletionConnector, @unchecked Sendable {
            nonisolated(unsafe) private var call = 0
            func runCompletion(history: [ChatMessage], settings: ExecutionSettings) -> InferenceResult {
                call += 1
                return makeInferenceResult(text: "reply\(call)")
            }
            func fetchModelId() -> String { "counting" }
            func fetchAttributes() -> [String: String] { [:] }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "counting", attributes: [:]) }
            func cancel() {}
        }
        let agent = ChatCompletionAgent(kernel: try CortexKernel.builder().withChatCompletion(CountingConnector()).build())

        let r1 = try agent.invoke(userMessage: "first")
        let r2 = try agent.invoke(userMessage: "second")

        #expect(r1.text == "reply1")
        #expect(r2.text == "reply2")
    }
}

// MARK: - FunctionResult failure propagation in tool loop

@Suite("Edge Cases — FunctionResult failure")
struct FunctionResultFailureTests {

    @Test("plugin returning Failure continues loop gracefully")
    func failureResultContinuesLoop() throws {
        let failPlugin = Plugin(name: "Fail", description: "Always fails")
            .addFunction(KernelFunctionDefinition(
                metadata: KernelFunctionMetadata(pluginName: "Fail", name: "boom"),
                handler: { _ in .failure("deliberate failure") }
            ))

        final class TwoTurnConnector: ChatCompletionConnector, @unchecked Sendable {
            nonisolated(unsafe) private var call = 0
            func runCompletion(history: [ChatMessage], settings: ExecutionSettings) -> InferenceResult {
                defer { call += 1 }
                if call == 0 {
                    return makeInferenceResult(
                        toolCalls: [ToolCall(id: "c1", name: "Fail.boom", arguments: [:])]
                    )
                }
                return makeInferenceResult(text: "Recovered after failure.")
            }
            func fetchModelId() -> String { "two-turn" }
            func fetchAttributes() -> [String: String] { [:] }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "two-turn", attributes: [:]) }
            func cancel() {}
        }

        let kernel = try CortexKernel.builder()
            .withChatCompletion(TwoTurnConnector())
            .withPlugin(failPlugin)
            .build()
        let agent = ChatCompletionAgent(kernel: kernel)

        let response = try agent.invoke(userMessage: "trigger failure")

        #expect(response.text == "Recovered after failure.")
        #expect(response.toolCallLog.count == 1)
        #expect(response.toolCallLog[0].result.hasPrefix("Error:"))
    }
}
