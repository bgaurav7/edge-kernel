import CortexKernelCore

import Testing
@testable import CortexKernel

// MARK: - Stub connector

private final class StubEmbeddingConnector: EmbeddingConnector, @unchecked Sendable {
    let dim: Int
    let modelId: String

    init(dim: Int = 4, modelId: String = "embed-stub-v1") {
        self.dim = dim
        self.modelId = modelId
    }

    func generateEmbedding(text: String) -> [Float] {
        (0..<dim).map { i in Float(i + text.count) / 100.0 }
    }

    func generateEmbeddings(texts: [String]) -> [[Float]] {
        texts.map { generateEmbedding(text: $0) }
    }

    func fetchModelInfo() -> ModelInfo {
        ModelInfo(modelId: modelId, attributes: [:])
    }

    func fetchModelId() -> String { modelId }
    func fetchAttributes() -> [String: String] { [:] }
    func cancel() {}
}

private let connector = StubEmbeddingConnector()

// MARK: - generateEmbedding

@Suite("EmbeddingConnector.generateEmbedding")
struct EmbeddingGenerateSingleTests {

    @Test("returns non-empty vector")
    func nonEmpty() {
        let v = connector.generateEmbedding(text: "hello")
        #expect(!v.isEmpty)
    }

    @Test("returns correct dimension")
    func correctDimension() {
        let v = connector.generateEmbedding(text: "test")
        #expect(v.count == 4)
    }

    @Test("all values are finite")
    func finiteValues() {
        let v = connector.generateEmbedding(text: "swift")
        for value in v { #expect(value.isFinite) }
    }

    @Test("empty string does not throw")
    func emptyString() {
        let v = connector.generateEmbedding(text: "")
        #expect(v.count == 4)
    }
}

// MARK: - generateEmbeddings

@Suite("EmbeddingConnector.generateEmbeddings")
struct EmbeddingGenerateBatchTests {

    @Test("returns one vector per input text")
    func countMatches() {
        let texts = ["alpha", "beta", "gamma"]
        let result = connector.generateEmbeddings(texts: texts)
        #expect(result.count == texts.count)
    }

    @Test("empty input returns empty output")
    func emptyInput() {
        let result = connector.generateEmbeddings(texts: [])
        #expect(result.isEmpty)
    }

    @Test("batch preserves order relative to single calls")
    func preservesOrder() {
        let texts = ["first", "second"]
        let batch = connector.generateEmbeddings(texts: texts)
        let single0 = connector.generateEmbedding(text: "first")
        let single1 = connector.generateEmbedding(text: "second")
        #expect(batch[0] == single0)
        #expect(batch[1] == single1)
    }

    @Test("single-element batch equals single call")
    func singleElementParity() {
        let text = "singleton"
        let batch = connector.generateEmbeddings(texts: [text])
        let single = connector.generateEmbedding(text: text)
        #expect(batch[0] == single)
    }
}

// MARK: - fetchModelInfo

@Suite("EmbeddingConnector.fetchModelInfo")
struct EmbeddingModelInfoTests {

    @Test("returns non-nil ModelInfo")
    func returnsModelInfo() {
        let info = connector.fetchModelInfo()
        #expect(!info.modelId.isEmpty)
    }

    @Test("modelId matches expected value")
    func modelIdCorrect() {
        let info = connector.fetchModelInfo()
        #expect(info.modelId == "embed-stub-v1")
    }

    @Test("repeated calls return consistent modelId")
    func idempotent() {
        let a = connector.fetchModelInfo()
        let b = connector.fetchModelInfo()
        #expect(a.modelId == b.modelId)
    }
}
