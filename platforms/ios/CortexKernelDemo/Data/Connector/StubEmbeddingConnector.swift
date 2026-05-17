import CortexKernel

/// Deterministic stub embeddings for the demo app.
final class StubEmbeddingConnector: EmbeddingConnector, @unchecked Sendable {
    static let embeddingDim = 4
    static let modelId = "stub-embedding-v1"

    func generateEmbedding(text: String) -> [Float] {
        let seed = abs(text.hashValue)
        return (0..<Self.embeddingDim).map { i in
            Float((seed + i * 31) % 1000) / 1000
        }
    }

    func generateEmbeddings(texts: [String]) -> [[Float]] {
        texts.map { generateEmbedding(text: $0) }
    }

    func fetchModelInfo() -> ModelInfo {
        ModelInfo(
            modelId: Self.modelId,
            attributes: [
                "connector_name": "StubEmbedding",
                "embedding_dim": String(Self.embeddingDim),
            ]
        )
    }
}
