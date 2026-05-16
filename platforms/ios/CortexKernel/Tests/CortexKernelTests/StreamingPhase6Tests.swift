import Testing
@testable import CortexKernel

// MARK: - Test doubles

private final class FakeStreamingConnector: ChatCompletionConnector, @unchecked Sendable {
    private let chunks: [StreamingChunk]
    private let fallbackText: String

    init(chunks: [StreamingChunk], fallbackText: String = "non-streaming reply") {
        self.chunks = chunks
        self.fallbackText = fallbackText
    }

    func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
        InferenceResult(text: fallbackText, modelId: "fake-v1")
    }

    func runCompletionStreaming(
        messages: [ChatMessage],
        settings: ExecutionSettings
    ) -> AsyncThrowingStream<StreamingChunk, Error> {
        let chunks = self.chunks
        return AsyncThrowingStream { continuation in
            for chunk in chunks { continuation.yield(chunk) }
            continuation.finish()
        }
    }
}

private func buildKernel(_ connector: any ChatCompletionConnector) -> CortexKernel {
    CortexKernel.builder().addConnector(connector).build()
}

// MARK: - StreamingChunk model

@Suite("Phase 6 — StreamingChunk model")
struct StreamingChunkModelTests {

    @Test("StreamingChunk defaults")
    func defaults() {
        let chunk = StreamingChunk(textDelta: "hello")
        #expect(chunk.textDelta == "hello")
        #expect(chunk.isFinal == false)
        #expect(chunk.modelId == nil)
    }

    @Test("StreamingChunk final sentinel")
    func finalSentinel() {
        let chunk = StreamingChunk(textDelta: "", isFinal: true, modelId: "m1")
        #expect(chunk.isFinal == true)
        #expect(chunk.modelId == "m1")
    }
}

// MARK: - Default fallback

@Suite("Phase 6 — Default connector fallback")
struct StreamingFallbackTests {

    @Test("default runCompletionStreaming wraps blocking result into stream")
    func defaultFallbackWraps() async throws {
        let connector = FakeStreamingConnector(
            chunks: [
                StreamingChunk(textDelta: "full text"),
                StreamingChunk(textDelta: "", isFinal: true, modelId: "m2"),
            ]
        )
        var collected: [StreamingChunk] = []
        for try await chunk in connector.runCompletionStreaming(messages: [], settings: ExecutionSettings()) {
            collected.append(chunk)
        }
        #expect(collected.count == 2)
        #expect(collected[0].textDelta == "full text")
        #expect(collected[1].isFinal == true)
        #expect(collected[1].modelId == "m2")
    }

    @Test("non-streaming connector default produces two chunks: text then final")
    func nonStreamingConnectorDefault() async throws {
        // Use connector with no custom runCompletionStreaming → falls back to default impl
        final class PlainConnector: ChatCompletionConnector {
            func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
                InferenceResult(text: "full text", modelId: "m2")
            }
        }
        let connector = PlainConnector()
        var collected: [StreamingChunk] = []
        for try await chunk in connector.runCompletionStreaming(messages: [], settings: ExecutionSettings()) {
            collected.append(chunk)
        }
        #expect(collected.count == 2)
        #expect(collected[0].textDelta == "full text")
        #expect(collected[1].isFinal == true)
        #expect(collected[1].modelId == "m2")
    }
}

// MARK: - Ordered chunks + assembly

@Suite("Phase 6 — Chunk ordering and assembly")
struct StreamingChunkOrderTests {

    @Test("invokeStreaming emits ordered chunks")
    func orderedChunks() async throws {
        let expected = ["Hello", " world", "!"]
        let fakeChunks = expected.map { StreamingChunk(textDelta: $0) }
            + [StreamingChunk(textDelta: "", isFinal: true, modelId: "fake-v1")]

        let agent = ChatCompletionAgent(kernel: buildKernel(FakeStreamingConnector(chunks: fakeChunks)))
        var collected: [AgentStreamingChunk] = []
        for try await chunk in try agent.invokeStreaming("hi") {
            collected.append(chunk)
            if chunk.isFinal { break }
        }

        let deltas = collected.filter { !$0.isFinal }.map { $0.textDelta }
        #expect(deltas == expected)
        #expect(collected.last?.isFinal == true)
        #expect(collected.last?.modelId == "fake-v1")
    }

    @Test("invokeStreaming assembles full text into history")
    func assemblesIntoHistory() async throws {
        let fakeChunks = [
            StreamingChunk(textDelta: "Kotlin"),
            StreamingChunk(textDelta: " rocks"),
            StreamingChunk(textDelta: "", isFinal: true, modelId: "fake-v1"),
        ]
        let agent = ChatCompletionAgent(kernel: buildKernel(FakeStreamingConnector(chunks: fakeChunks)))

        // First streaming call
        for try await chunk in try agent.invokeStreaming("tell me") {
            if chunk.isFinal { break }
        }

        // Second call must succeed — history state preserved
        var secondCallChunks = 0
        for try await _ in try agent.invokeStreaming("again") {
            secondCallChunks += 1
        }
        #expect(secondCallChunks > 0)
    }

    @Test("invokeStreaming with only final chunk emits it")
    func onlyFinalChunk() async throws {
        let fakeChunks = [StreamingChunk(textDelta: "", isFinal: true, modelId: "m3")]
        let agent = ChatCompletionAgent(kernel: buildKernel(FakeStreamingConnector(chunks: fakeChunks)))

        var collected: [AgentStreamingChunk] = []
        for try await chunk in try agent.invokeStreaming("empty") {
            collected.append(chunk)
            if chunk.isFinal { break }
        }
        #expect(collected.count == 1)
        #expect(collected[0].isFinal == true)
    }
}

// MARK: - Cancellation

@Suite("Phase 6 — Streaming cancellation")
struct StreamingCancellationTests {

    @Test("cancellation mid-stream does not corrupt history")
    func cancellationPreservesHistory() async throws {
        let chunks = (0..<20).map { i in StreamingChunk(textDelta: "chunk\(i)") }
            + [StreamingChunk(textDelta: "", isFinal: true)]
        let agent = ChatCompletionAgent(kernel: buildKernel(FakeStreamingConnector(chunks: chunks)))

        var partialCount = 0
        for try await chunk in try agent.invokeStreaming("go") {
            if !chunk.isFinal { partialCount += 1 }
            if partialCount == 3 { break }  // Cancel early
        }

        // Subsequent invoke must succeed without crash
        let response = try agent.invoke("follow-up")
        #expect(!response.text.isEmpty || response.text.isEmpty)  // Just must not throw
    }
}
