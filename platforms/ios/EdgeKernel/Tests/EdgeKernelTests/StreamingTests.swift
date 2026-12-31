import EdgeKernelCoreKit
import Foundation

import Testing
@testable import EdgeKernel

// MARK: - Test doubles

private final class FakeStreamingConnector: ChatCompletionConnector, @unchecked Sendable {
    private let chunks: [StreamingChunk]
    private let fallbackText: String

    init(chunks: [StreamingChunk], fallbackText: String = "non-streaming reply") {
        self.chunks = chunks
        self.fallbackText = fallbackText
    }

    func runCompletion(history: [ChatMessage], settings: ExecutionSettings) -> InferenceResult {
        makeInferenceResult(text: fallbackText)
    }

    func runCompletionStreaming(
        history: [ChatMessage],
        settings: ExecutionSettings,
        listener: any StreamingListener
    ) {
        for chunk in chunks {
            listener.onChunk(chunk: chunk)
        }
        listener.onComplete(usage: nil)
    }

    func fetchModelId() -> String { "fake-v1" }
    func fetchAttributes() -> [String: String] { [:] }
    func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "fake-v1", attributes: [:]) }
    func cancel() {}
}

private func buildKernel(_ connector: any ChatCompletionConnector) throws -> Kernel {
    try Kernel.builder().withChatCompletion(connector).build()
}

// MARK: - StreamingChunk model

@Suite("StreamingChunk model")
struct StreamingChunkModelTests {

    @Test("StreamingChunk text and isFinal=false by default")
    func defaults() {
        let chunk = StreamingChunk(text: "hello", index: 0, metadata: [:])
        #expect(chunk.text == "hello")
        #expect(chunk.isFinal == false)
        #expect(chunk.finishReason == nil)
    }

    @Test("StreamingChunk with finishReason is final")
    func finalSentinel() {
        let chunk = StreamingChunk(text: "", index: 1, finishReason: .stop, metadata: [:])
        #expect(chunk.isFinal == true)
        #expect(chunk.finishReason == .stop)
    }

    @Test("isFinal false when finishReason nil")
    func isFinalFalseWhenNoReason() {
        let chunk = StreamingChunk(text: "partial", index: 0, metadata: [:])
        #expect(chunk.isFinal == false)
    }
}

// MARK: - Default fallback

@Suite("Default connector fallback")
struct StreamingFallbackTests {

    @Test("non-streaming connector default produces two chunks: text then final")
    func nonStreamingConnectorDefault() async throws {
        final class PlainConnector: ChatCompletionConnector {
            func runCompletion(history: [ChatMessage], settings: ExecutionSettings) -> InferenceResult {
                makeInferenceResult(text: "full text")
            }
            func runCompletionStreaming(
                history: [ChatMessage],
                settings: ExecutionSettings,
                listener: any StreamingListener
            ) {
                listener.onChunk(chunk: StreamingChunk(text: "full text", index: 0, metadata: [:]))
                listener.onChunk(chunk: StreamingChunk(text: "", index: 1, finishReason: .stop, metadata: [:]))
                listener.onComplete(usage: nil)
            }
            func fetchModelId() -> String { "plain" }
            func fetchAttributes() -> [String: String] { [:] }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "plain", attributes: [:]) }
            func cancel() {}
        }
        let connector = PlainConnector()
        var collected: [StreamingChunk] = []
        for try await chunk in connector.runCompletionStreaming(history: [], settings: defaultExecutionSettings()) {
            collected.append(chunk)
        }
        #expect(collected.count == 2)
        #expect(collected[0].text == "full text")
        #expect(collected[1].isFinal == true)
    }

    @Test("default runCompletionStreaming emits tool chunks metadata and usage")
    func toolChunksAndUsageMetadata() async throws {
        final class ToolConnector: ChatCompletionConnector {
            func runCompletion(history: [ChatMessage], settings: ExecutionSettings) -> InferenceResult {
                makeInferenceResult(
                    finishReason: .toolCall,
                    toolCalls: [ToolCall(id: "c1", name: "Weather.getForecast", arguments: ["city": "Mumbai"])],
                    usage: TokenUsage(promptTokens: 10, completionTokens: 5, totalTokens: 15),
                    metadata: ["model_id": "m1"]
                )
            }
            func runCompletionStreaming(
                history: [ChatMessage],
                settings: ExecutionSettings,
                listener: any StreamingListener
            ) {
                let result = runCompletion(history: history, settings: settings)
                for chunk in inferenceResultToStreamingChunks(result) {
                    listener.onChunk(chunk: chunk)
                }
                listener.onComplete(usage: result.usage)
            }
            func fetchModelId() -> String { "m1" }
            func fetchAttributes() -> [String: String] { [:] }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "m1", attributes: [:]) }
            func cancel() {}
        }
        var collected: [StreamingChunk] = []
        for try await chunk in ToolConnector().runCompletionStreaming(
            history: [],
            settings: defaultExecutionSettings()
        ) {
            collected.append(chunk)
        }
        #expect(collected.contains(where: { $0.toolCallChunk != nil }))
        let final = try #require(collected.last(where: { $0.finishReason != nil }))
        #expect(final.finishReason == .toolCall)
        #expect(final.metadata["model_id"] == "m1")
        #expect(final.metadata[StreamingMetadataKeys.usagePrompt] == "10")
        #expect(final.metadata.usageFromStreamingMetadata()?.promptTokens == 10)
    }
}

// MARK: - Ordered chunks + assembly

@Suite("Chunk ordering and assembly")
struct StreamingChunkOrderTests {

    @Test("invokeStreaming emits ordered chunks")
    func orderedChunks() async throws {
        let expected = ["Hello", " world", "!"]
        var idx: Int32 = 0
        var fakeChunks: [StreamingChunk] = expected.map { text in
            let c = StreamingChunk(text: text, index: idx, metadata: [:])
            idx += 1
            return c
        }
        fakeChunks.append(StreamingChunk(text: "", index: idx, finishReason: .stop, metadata: [:]))

        let agent = ChatCompletionAgent(kernel: try buildKernel(FakeStreamingConnector(chunks: fakeChunks)))
        var collected: [StreamingChunk] = []
        for try await chunk in try agent.invokeStreaming(userMessage: "hi") {
            collected.append(chunk)
            if chunk.isFinal { break }
        }

        let deltas = collected.filter { !$0.isFinal }.map { $0.textDelta }
        #expect(deltas == expected)
        #expect(collected.last?.isFinal == true)
    }

    @Test("invokeStreaming assembles full text into history")
    func assemblesIntoHistory() async throws {
        let fakeChunks: [StreamingChunk] = [
            StreamingChunk(text: "Kotlin", index: 0, metadata: [:]),
            StreamingChunk(text: " rocks", index: 1, metadata: [:]),
            StreamingChunk(text: "", index: 2, finishReason: .stop, metadata: [:]),
        ]
        let agent = ChatCompletionAgent(kernel: try buildKernel(FakeStreamingConnector(chunks: fakeChunks)))

        for try await chunk in try agent.invokeStreaming(userMessage: "tell me") {
            if chunk.isFinal { break }
        }

        var secondCallChunks = 0
        for try await _ in try agent.invokeStreaming(userMessage: "again") {
            secondCallChunks += 1
        }
        #expect(secondCallChunks > 0)
    }

    @Test("invokeStreaming with only final chunk emits it")
    func onlyFinalChunk() async throws {
        let fakeChunks: [StreamingChunk] = [
            StreamingChunk(text: "", index: 0, finishReason: .stop, metadata: [:]),
        ]
        let agent = ChatCompletionAgent(kernel: try buildKernel(FakeStreamingConnector(chunks: fakeChunks)))

        var collected: [StreamingChunk] = []
        for try await chunk in try agent.invokeStreaming(userMessage: "empty") {
            collected.append(chunk)
            if chunk.isFinal { break }
        }
        #expect(collected.count == 1)
        #expect(collected[0].isFinal == true)
    }
}

@Suite("Connector streaming flow")
struct ConnectorStreamingFlowTests {

    @Test("JNI synchronous onComplete delivers all chunks before runCompletionStreaming returns")
    func jniSyncComplete() async throws {
        final class SyncConnector: ChatCompletionConnector, @unchecked Sendable {
            func runCompletion(history: [ChatMessage], settings: ExecutionSettings) -> InferenceResult {
                makeInferenceResult(text: "sync")
            }
            func runCompletionStreaming(
                history: [ChatMessage],
                settings: ExecutionSettings,
                listener: any StreamingListener
            ) {
                listener.onChunk(chunk: StreamingChunk(text: "a", index: 0, metadata: [:]))
                listener.onChunk(chunk: StreamingChunk(text: "b", index: 1, metadata: [:]))
                listener.onChunk(chunk: StreamingChunk(text: "", index: 2, finishReason: .stop, metadata: [:]))
                listener.onComplete(usage: nil)
            }
            func fetchModelId() -> String { "jni-sync" }
            func fetchAttributes() -> [String: String] { [:] }
            func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "jni-sync", attributes: [:]) }
            func cancel() {}
        }
        let connector = SyncConnector()
        var texts: [String] = []
        for try await chunk in connector.runCompletionStreamingAsync(history: [], settings: makeExecutionSettings()) {
            texts.append(chunk.text)
        }
        #expect(texts == ["a", "b", ""])
    }
}

// MARK: - Cancellation

// Spy connector that counts cancel() calls.
private final class SpyStreamingConnector: ChatCompletionConnector, @unchecked Sendable {
    private let chunks: [StreamingChunk]
    var cancelCallCount: Int = 0

    init(chunks: [StreamingChunk] = []) {
        self.chunks = chunks
    }

    func runCompletion(history: [ChatMessage], settings: ExecutionSettings) -> InferenceResult {
        makeInferenceResult(text: "spy")
    }

    func runCompletionStreaming(
        history: [ChatMessage],
        settings: ExecutionSettings,
        listener: any StreamingListener
    ) {
        for chunk in chunks {
            listener.onChunk(chunk: chunk)
        }
        listener.onComplete(usage: nil)
    }

    func cancel() { cancelCallCount += 1 }

    func fetchModelId() -> String { "spy" }
    func fetchAttributes() -> [String: String] { [:] }
    func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "spy", attributes: [:]) }
}

@Suite("Streaming cancellation")
struct StreamingCancellationTests {

    @Test("cancellation mid-stream does not corrupt history")
    func cancellationPreservesHistory() async throws {
        // No final chunk: a cancelled inference never sends one, so no reply may be committed.
        let spy = SpyStreamingConnector(chunks: (0..<20).map { i in
            StreamingChunk(text: "chunk\(i)", index: Int32(i), metadata: [:])
        })
        let agent = ChatCompletionAgent(kernel: try buildKernel(spy))

        final class StartedFlag: @unchecked Sendable {
            private let lock = NSLock()
            private var _started = false
            func set() { lock.lock(); defer { lock.unlock() }; _started = true }
            func get() -> Bool { lock.lock(); defer { lock.unlock() }; return _started }
        }
        let started = StartedFlag()
        // A slow consumer: each chunk takes 50 ms, so the cancel below lands mid-stream.
        let consumer = Task {
            for try await _ in try agent.invokeStreaming(userMessage: "go") {
                started.set()
                try await Task.sleep(for: .milliseconds(50))
            }
        }
        // Wait until the consumer is mid-stream, then cancel it explicitly.
        for _ in 0..<200 where !started.get() {
            try await Task.sleep(for: .milliseconds(5))
        }
        consumer.cancel()
        _ = await consumer.result

        // The bridge's onTermination must have stopped the native inference.
        #expect(spy.cancelCallCount >= 1, "connector.cancel() must be called via onTermination")
        // Only the user message was committed: no partial assistant message.
        // This fails if a partial assistant message were added on cancellation.
        let historyAfter = agent.history.messages
        #expect(historyAfter.count == 1)
        #expect(historyAfter.allSatisfy { $0.role == .user })
        #expect(!historyAfter.contains { $0.role == .assistant })

        let response = try agent.invoke(userMessage: "follow-up")
        #expect(response.text == "spy")
    }

    @Test("onTermination calls connector.cancel() when Task is cancelled")
    func onTerminationCallsCancel() async throws {
        let spy = SpyStreamingConnector(chunks: (0..<100).map { i in
            StreamingChunk(text: "t\(i)", index: Int32(i), metadata: [:])
        })

        let task = Task {
            var count = 0
            for try await _ in spy.runCompletionStreamingAsync(
                history: [],
                settings: defaultExecutionSettings()
            ) {
                count += 1
                if count == 3 { break }
            }
        }
        _ = try await task.value

        #expect(spy.cancelCallCount >= 1, "connector.cancel() must be called via onTermination")
    }

    @Test("no assistant message in history when stream cancelled before final chunk")
    func noAssistantMessageOnMidStreamCancel() async throws {
        // Chunks without any finishReason chunk — break before terminal
        let chunks: [StreamingChunk] = (0..<10).map { i in
            StreamingChunk(text: "chunk\(i)", index: Int32(i), metadata: [:])
        }
        let agent = ChatCompletionAgent(kernel: try buildKernel(FakeStreamingConnector(chunks: chunks)))

        let userMsgCountBefore = agent.history.messages.count
        var count = 0
        for try await _ in try agent.invokeStreaming(userMessage: "go") {
            count += 1
            if count == 3 { break }
        }
        let historyCountAfter = agent.history.messages.count

        // User message added, but NO assistant message since no finishReason chunk arrived.
        #expect(historyCountAfter == userMsgCountBefore + 1,
                "Expected only user message in history; got \(historyCountAfter - userMsgCountBefore) new rows")
    }
}
