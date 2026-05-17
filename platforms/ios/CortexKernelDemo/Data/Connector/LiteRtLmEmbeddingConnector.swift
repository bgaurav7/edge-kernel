import CortexKernel
import CortexKernelAiLiteRtLm
import CortexKernelCore
import Foundation

/// Adapts Core `LiteRtLmEmbedding` to the SDK `EmbeddingConnector` protocol.
/// Protocol conformance is in `LiteRtLmEmbeddingConnector+SDK.swift`.
final class LiteRtLmEmbeddingConnector: @unchecked Sendable {

    nonisolated func generateEmbedding(text: String) -> [Float] {
        guard let engine = try? LiteRtLmConnectorFactory.embedding() else { return [] }
        return engine.generateEmbedding(text: text)
    }

    nonisolated func generateEmbeddings(texts: [String]) -> [[Float]] {
        guard let engine = try? LiteRtLmConnectorFactory.embedding() else { return [] }
        return engine.generateEmbeddings(texts: texts)
    }

    nonisolated func fetchModelInfo() -> ModelInfo {
        (try? LiteRtLmConnectorFactory.embedding().fetchModelInfo())
            ?? ModelInfo(modelId: "litertlm-embedding-unavailable", attributes: [:])
    }
}
