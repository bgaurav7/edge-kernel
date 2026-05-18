import CortexKernelCore

import XCTest
@testable import CortexKernel

final class EmbeddingTests: XCTestCase {

    private final class FakeEmbeddingConnector: EmbeddingConnector, @unchecked Sendable {
        func generateEmbedding(text: String) -> [Float] { [0.1, 0.2] }
        func generateEmbeddings(texts: [String]) -> [[Float]] { texts.map { _ in [0.1] } }
        func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "embed-v1", attributes: [:]) }
        func fetchModelId() -> String { "embed-v1" }
        func fetchAttributes() -> [String: String] { [:] }
        func cancel() {}
    }

    func testEmbeddingConnectorCanBeRegisteredAndRetrieved() throws {
        let connector = FakeEmbeddingConnector()
        let kernel = try CortexKernel.builder()
            .withEmbeddings(connector)
            .build(allowMissingChatCompletion: true)

        let retrieved = kernel.getService(EmbeddingConnector.self)
        XCTAssertNotNil(retrieved)

        let required: any EmbeddingConnector = try kernel.getRequiredService(EmbeddingConnector.self)
        XCTAssertEqual(required.generateEmbedding(text: "test"), [0.1, 0.2])
    }

    func testEmbeddingConnectorRegistrationViaBuilder() throws {
        let connector = FakeEmbeddingConnector()
        let kernel = try KernelBuilder()
            .withEmbeddings(connector)
            .build(allowMissingChatCompletion: true)

        XCTAssertNotNil(kernel.getService(EmbeddingConnector.self))
    }
}
