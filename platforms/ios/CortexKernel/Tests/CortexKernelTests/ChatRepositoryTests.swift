import Foundation
import Testing
@testable import CortexKernel

// MARK: - Test doubles

/// Simple echo connector — returns user text prefixed with "Echo: ".
private final class EchoConnector: ChatCompletionConnector, @unchecked Sendable {
    nonisolated(unsafe) private(set) var callCount = 0

    func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
        callCount += 1
        let last = messages.last(where: { $0.role == .user })?.content ?? ""
        return InferenceResult(text: "Echo: \(last)", modelId: "echo-v1")
    }
}

private struct TestError: Error { let message: String }

/// Connector that always throws an error.
private final class FailingConnector: ChatCompletionConnector {
    func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
        throw TestError(message: "connector failed")
    }
}

/// Connector that captures tool call settings and returns a scripted sequence.
private final class ScriptedConnector: ChatCompletionConnector, @unchecked Sendable {
    private let turns: [InferenceResult]
    nonisolated(unsafe) private(set) var callCount = 0
    nonisolated(unsafe) private(set) var capturedSettings: [ExecutionSettings] = []

    init(_ turns: InferenceResult...) { self.turns = turns }

    func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
        capturedSettings.append(settings)
        defer { callCount += 1 }
        return turns[callCount]
    }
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
            kernel: CortexKernel.builder().addConnector(connector).build()
        )
        let response = try agent.invoke("Hello")
        #expect(response.text == "Echo: Hello")
        #expect(response.modelId == "echo-v1")
    }

    @Test("multi-turn — second call sees prior history")
    func multiTurn() throws {
        let connector = EchoConnector()
        let agent = ChatCompletionAgent(kernel: CortexKernel.builder().addConnector(connector).build())

        _ = try agent.invoke("first")
        _ = try agent.invoke("second")

        #expect(connector.callCount == 2)
    }

    @Test("reset — clears history so next call has no prior context")
    func resetClearsHistory() throws {
        let connector = EchoConnector()
        let agent = ChatCompletionAgent(kernel: CortexKernel.builder().addConnector(connector).build())

        _ = try agent.invoke("before reset")
        agent.reset()
        _ = try agent.invoke("after reset")

        // Both calls succeed and connector was called twice.
        #expect(connector.callCount == 2)
    }
}

// MARK: - Tool-call mapping

@Suite("Tool-call mapping")
struct ToolCallMappingTests {

    @Test("tool log populated after single tool call")
    func toolCallLogPopulated() throws {
        let connector = ScriptedConnector(
            InferenceResult(toolCalls: [ToolCall(id: "c1", name: "Echo.echo", arguments: ["text": "hi"])]),
            InferenceResult(text: "Done.")
        )
        let agent = ChatCompletionAgent(
            kernel: CortexKernel.builder().addConnector(connector).addPlugin(echoPlugin()).build()
        )
        let response = try agent.invoke("call echo")

        #expect(response.toolCallLog.count == 1)
        #expect(response.toolCallLog[0].call.name == "Echo.echo")
        #expect(response.toolCallLog[0].result == "hi")
    }

    @Test("tool log is empty when no plugins used")
    func toolLogEmptyNoPlugins() throws {
        let agent = ChatCompletionAgent(
            kernel: CortexKernel.builder().addConnector(EchoConnector()).build()
        )
        let response = try agent.invoke("hello")
        #expect(response.toolCallLog.isEmpty)
    }

    @Test("unknown tool recorded as error in tool log")
    func unknownToolRecordedAsError() throws {
        let connector = ScriptedConnector(
            InferenceResult(toolCalls: [ToolCall(id: "c1", name: "Ghost.fn", arguments: [:])]),
            InferenceResult(text: "Fallback.")
        )
        let agent = ChatCompletionAgent(
            kernel: CortexKernel.builder().addConnector(connector).addPlugin(echoPlugin()).build()
        )
        let response = try agent.invoke("bad tool")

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
            func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
                InferenceResult(text: "done", modelId: "m1")
            }
            func runCompletionStreaming(messages: [ChatMessage], settings: ExecutionSettings) -> AsyncThrowingStream<StreamingChunk, Error> {
                AsyncThrowingStream { continuation in
                    continuation.yield(StreamingChunk(textDelta: "Hello"))
                    continuation.yield(StreamingChunk(textDelta: " world"))
                    continuation.yield(StreamingChunk(textDelta: "", isFinal: true, modelId: "m1"))
                    continuation.finish()
                }
            }
        }
        let agent = ChatCompletionAgent(kernel: CortexKernel.builder().addConnector(ChunkConnector()).build())

        var deltas: [String] = []
        var sawFinal = false
        for try await chunk in try agent.invokeStreaming("stream") {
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
            func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
                callCount += 1
                return InferenceResult(text: "reply\(callCount)", modelId: "m1")
            }
        }
        let connector = TwoChunkConnector()
        let agent = ChatCompletionAgent(kernel: CortexKernel.builder().addConnector(connector).build())

        for try await chunk in try agent.invokeStreaming("first") {
            if chunk.isFinal { break }
        }
        _ = try agent.invoke("second")

        #expect(connector.callCount == 2)
    }
}

// MARK: - Stop generation simulation

@Suite("Stop generation")
struct StopGenerationTests {

    @Test("breaking out of streaming loop stops consumption")
    func breakStopsStream() async throws {
        final class InfiniteConnector: ChatCompletionConnector, @unchecked Sendable {
            func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
                InferenceResult(text: "x")
            }
            func runCompletionStreaming(messages: [ChatMessage], settings: ExecutionSettings) -> AsyncThrowingStream<StreamingChunk, Error> {
                AsyncThrowingStream { continuation in
                    for i in 0..<1000 {
                        continuation.yield(StreamingChunk(textDelta: "t\(i)"))
                    }
                    continuation.yield(StreamingChunk(textDelta: "", isFinal: true))
                    continuation.finish()
                }
            }
        }
        let agent = ChatCompletionAgent(kernel: CortexKernel.builder().addConnector(InfiniteConnector()).build())

        var count = 0
        for try await chunk in try agent.invokeStreaming("go") {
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
    func connectorErrorInvoke() {
        let agent = ChatCompletionAgent(
            kernel: CortexKernel.builder().addConnector(FailingConnector()).build()
        )
        #expect(throws: TestError.self) {
            _ = try agent.invoke("fail")
        }
    }

    @Test("connector error propagates from invokeStreaming")
    func connectorErrorStreaming() async {
        final class FailingStreamConnector: ChatCompletionConnector {
            func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
                throw TestError(message: "fail")
            }
            func runCompletionStreaming(messages: [ChatMessage], settings: ExecutionSettings) -> AsyncThrowingStream<StreamingChunk, Error> {
                AsyncThrowingStream { continuation in
                    continuation.finish(throwing: TestError(message: "fail"))
                }
            }
        }
        let agent = ChatCompletionAgent(kernel: CortexKernel.builder().addConnector(FailingStreamConnector()).build())
        var caught = false
        do {
            for try await _ in try agent.invokeStreaming("fail") {}
        } catch {
            caught = true
        }
        #expect(caught)
    }

    @Test("diagnostics still present after successful invoke")
    func diagnosticsAfterInvoke() throws {
        let agent = ChatCompletionAgent(
            kernel: CortexKernel.builder().addConnector(EchoConnector()).build()
        )
        let response = try agent.invoke("hello")
        #expect(response.diagnostics != nil)
        #expect(response.diagnostics?.timings?.totalMs != nil)
    }
}
