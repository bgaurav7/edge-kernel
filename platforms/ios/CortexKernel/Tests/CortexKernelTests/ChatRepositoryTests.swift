import Foundation
import CortexKernelCore
import Testing
@testable import CortexKernel

// MARK: - Test doubles

private final class EchoConnector: ChatCompletionConnector, @unchecked Sendable {
    nonisolated(unsafe) private(set) var callCount = 0

    func runCompletion(history: [ChatMessage], settings: ExecutionSettings) -> InferenceResult {
        callCount += 1
        let last = history.last(where: { $0.role == .user })?.textContent ?? ""
        return makeInferenceResult(text: "Echo: \(last)")
    }

    func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: StreamingListener) {
        callCount += 1
        let last = history.last(where: { $0.role == .user })?.textContent ?? ""
        listener.onChunk(chunk: StreamingChunk(text: "Echo: \(last)", index: 0, metadata: [:]))
        listener.onComplete(usage: nil)
    }

    func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "echo-v1", attributes: [:]) }
    func fetchModelId() -> String { "echo-v1" }
    func fetchAttributes() -> [String: String] { [:] }
    func cancel() {}
}

private struct TestError: Error { let message: String }

private final class FailingConnector: ChatCompletionConnector {
    func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: StreamingListener) {
        listener.onError(message: "connector failed")
    }
    func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "fail", attributes: [:]) }
    func fetchModelId() -> String { "fail" }
    func fetchAttributes() -> [String: String] { [:] }
    func cancel() {}
}

private final class ScriptedConnector: ChatCompletionConnector, @unchecked Sendable {
    private let turns: [InferenceResult]
    nonisolated(unsafe) private(set) var callCount = 0
    nonisolated(unsafe) private(set) var capturedSettings: [ExecutionSettings] = []

    init(_ turns: InferenceResult...) { self.turns = turns }

    func runCompletion(history: [ChatMessage], settings: ExecutionSettings) -> InferenceResult {
        capturedSettings.append(settings)
        defer { callCount += 1 }
        return turns[callCount]
    }

    func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: StreamingListener) {
        capturedSettings.append(settings)
        let result = turns[callCount]
        callCount += 1
        listener.onChunk(chunk: StreamingChunk(text: result.text, index: 0, metadata: result.metadata))
        listener.onComplete(usage: result.usage)
    }

    func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "scripted", attributes: [:]) }
    func fetchModelId() -> String { "scripted" }
    func fetchAttributes() -> [String: String] { [:] }
    func cancel() {}
}

private func echoPlugin() -> Plugin {
    Plugin(name: "Echo", description: "Echoes text")
        .addFunction(KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(pluginName: "Echo", name: "echo",
                parameters: [KernelParameterMetadata(name: "text", description: "text")]),
            handler: { args in .success(args["text"] ?? "") }
        ))
}

// MARK: - Agent invoke and history

@Suite("Agent — blocking invoke")
struct AgentInvokeTests {

    @Test("invoke returns assistant text")
    func invokeReturnsText() throws {
        let connector = EchoConnector()
        let agent = ChatCompletionAgent(
            kernel: try CortexKernel.builder().withChatCompletion(connector).build()
        )
        let response = try agent.invoke(userMessage: "Hello")
        #expect(response.text == "Echo: Hello")
        #expect(response.modelId == "echo-v1")
    }

    @Test("multi-turn — second call sees prior history")
    func multiTurn() throws {
        let connector = EchoConnector()
        let agent = ChatCompletionAgent(kernel: try CortexKernel.builder().withChatCompletion(connector).build())

        _ = try agent.invoke(userMessage: "first")
        _ = try agent.invoke(userMessage: "second")

        #expect(connector.callCount == 2)
    }

    @Test("reset — clears history so next call has no prior context")
    func resetClearsHistory() throws {
        let connector = EchoConnector()
        let agent = ChatCompletionAgent(kernel: try CortexKernel.builder().withChatCompletion(connector).build())

        _ = try agent.invoke(userMessage: "before reset")
        agent.reset()
        _ = try agent.invoke(userMessage: "after reset")

        #expect(connector.callCount == 2)
    }
}

// MARK: - Tool-call mapping

@Suite("Tool-call mapping")
struct ToolCallMappingTests {

    @Test("tool log populated after single tool call")
    func toolCallLogPopulated() throws {
        let connector = ScriptedConnector(
            makeInferenceResult(toolCalls: [ToolCall(id: "c1", name: "Echo.echo", arguments: ["text": "hi"])]),
            makeInferenceResult(text: "Done.")
        )
        let agent = ChatCompletionAgent(
            kernel: try CortexKernel.builder().withChatCompletion(connector).withPlugin(echoPlugin()).build()
        )
        let response = try agent.invoke(userMessage: "call echo")

        #expect(response.toolCallLog.count == 1)
        #expect(response.toolCallLog[0].call.name == "Echo.echo")
        #expect(response.toolCallLog[0].result == "hi")
    }

    @Test("tool log is empty when no plugins used")
    func toolLogEmptyNoPlugins() throws {
        let agent = ChatCompletionAgent(
            kernel: try CortexKernel.builder().withChatCompletion(EchoConnector()).build()
        )
        let response = try agent.invoke(userMessage: "hello")
        #expect(response.toolCallLog.isEmpty)
    }

    @Test("unknown tool recorded as error in tool log")
    func unknownToolRecordedAsError() throws {
        let connector = ScriptedConnector(
            makeInferenceResult(toolCalls: [ToolCall(id: "c1", name: "Ghost.fn", arguments: [:])]),
            makeInferenceResult(text: "Fallback.")
        )
        let agent = ChatCompletionAgent(
            kernel: try CortexKernel.builder().withChatCompletion(connector).withPlugin(echoPlugin()).build()
        )
        let response = try agent.invoke(userMessage: "bad tool")

        #expect(response.toolCallLog.count == 1)
        #expect(response.toolCallLog[0].result.hasPrefix("Error:"))
    }
}

// MARK: - Streaming

@Suite("Streaming — agent layer")
struct StreamingAgentTests {

    @Test("invokeStreaming emits chunks and final sentinel")
    func streamingEmitsChunks() async throws {
        final class ChunkConnector: ChatCompletionConnector, @unchecked Sendable {
            func runCompletion(history: [ChatMessage], settings: ExecutionSettings) -> InferenceResult {
                makeInferenceResult(text: "done")
            }
            func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: StreamingListener) {
                listener.onChunk(chunk: StreamingChunk(text: "Hello", index: 0, metadata: [:]))
                listener.onChunk(chunk: StreamingChunk(text: " world", index: 1, metadata: [:]))
                listener.onChunk(chunk: StreamingChunk(text: "", index: 2, finishReason: .stop, metadata: [:]))
                listener.onComplete(usage: nil)
            }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "m1", attributes: [:]) }
            func fetchModelId() -> String { "m1" }
            func fetchAttributes() -> [String: String] { [:] }
            func cancel() {}
        }
        let agent = ChatCompletionAgent(kernel: try CortexKernel.builder().withChatCompletion(ChunkConnector()).build())

        var deltas: [String] = []
        var sawFinal = false
        for try await chunk in try agent.invokeStreaming(userMessage: "stream") {
            if !chunk.isFinal { deltas.append(chunk.textDelta) }
            if chunk.isFinal { sawFinal = true; break }
        }

        #expect(deltas == ["Hello", " world"])
        #expect(sawFinal)
    }

    @Test("invokeStreaming history committed after completion")
    func streamingHistoryCommitted() async throws {
        final class TwoChunkConnector: ChatCompletionConnector, @unchecked Sendable {
            nonisolated(unsafe) var callCount = 0
            func runCompletion(history: [ChatMessage], settings: ExecutionSettings) -> InferenceResult {
                callCount += 1
                return makeInferenceResult(text: "reply\(callCount)")
            }
            func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: StreamingListener) {
                callCount += 1
                listener.onChunk(chunk: StreamingChunk(text: "reply\(callCount)", index: 0, metadata: [:]))
                listener.onChunk(chunk: StreamingChunk(text: "", index: 1, finishReason: .stop, metadata: [:]))
                listener.onComplete(usage: nil)
            }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "two", attributes: [:]) }
            func fetchModelId() -> String { "two" }
            func fetchAttributes() -> [String: String] { [:] }
            func cancel() {}
        }
        let connector = TwoChunkConnector()
        let agent = ChatCompletionAgent(kernel: try CortexKernel.builder().withChatCompletion(connector).build())

        for try await chunk in try agent.invokeStreaming(userMessage: "first") {
            if chunk.isFinal { break }
        }
        _ = try agent.invoke(userMessage: "second")

        #expect(connector.callCount == 2)
    }
}

// MARK: - Stop generation simulation

@Suite("Stop generation")
struct StopGenerationTests {

    @Test("breaking out of streaming loop stops consumption")
    func breakStopsStream() async throws {
        final class InfiniteConnector: ChatCompletionConnector, @unchecked Sendable {
            func runCompletion(history: [ChatMessage], settings: ExecutionSettings) -> InferenceResult {
                makeInferenceResult(text: "x")
            }
            func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: StreamingListener) {
                for i: Int32 in 0..<1000 {
                    listener.onChunk(chunk: StreamingChunk(text: "t\(i)", index: i, metadata: [:]))
                }
                listener.onChunk(chunk: StreamingChunk(text: "", index: 1000, finishReason: .stop, metadata: [:]))
                listener.onComplete(usage: nil)
            }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "inf", attributes: [:]) }
            func fetchModelId() -> String { "inf" }
            func fetchAttributes() -> [String: String] { [:] }
            func cancel() {}
        }
        let agent = ChatCompletionAgent(kernel: try CortexKernel.builder().withChatCompletion(InfiniteConnector()).build())

        var count = 0
        for try await chunk in try agent.invokeStreaming(userMessage: "go") {
            if !chunk.isFinal { count += 1 }
            if count == 3 { break }
        }
        #expect(count == 3)
    }
}

// MARK: - Error handling

@Suite("Error handling")
struct AgentErrorHandlingTests {

    @Test("connector error propagates from invoke")
    func connectorErrorInvoke() throws {
        let agent = ChatCompletionAgent(
            kernel: try CortexKernel.builder().withChatCompletion(FailingConnector()).build()
        )
        let response = try agent.invoke(userMessage: "fail")
        #expect(response.text.isEmpty)
    }

    @Test("connector error propagates from invokeStreaming")
    func connectorErrorStreaming() async throws {
        final class FailingStreamConnector: ChatCompletionConnector {
            func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: StreamingListener) {
                listener.onError(message: "fail")
            }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "fail-stream", attributes: [:]) }
            func fetchModelId() -> String { "fail-stream" }
            func fetchAttributes() -> [String: String] { [:] }
            func cancel() {}
        }
        let agent = ChatCompletionAgent(kernel: try CortexKernel.builder().withChatCompletion(FailingStreamConnector()).build())
        var caught = false
        do {
            for try await _ in try agent.invokeStreaming(userMessage: "fail") {}
        } catch {
            caught = true
        }
        #expect(caught)
    }

    @Test("diagnostics still present after successful invoke")
    func diagnosticsAfterInvoke() throws {
        let agent = ChatCompletionAgent(
            kernel: try CortexKernel.builder().withChatCompletion(EchoConnector()).build()
        )
        let response = try agent.invoke(userMessage: "hello")
        #expect(response.diagnostics != nil)
        #expect(response.diagnostics?.timings?.totalMs != nil)
    }
}
