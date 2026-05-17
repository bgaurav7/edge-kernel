import XCTest
import CortexKernelCore
@testable import CortexKernel

final class EmbeddingTests: XCTestCase {
    
    private final class FakeEmbeddingConnector: EmbeddingConnector, @unchecked Sendable {
        func generateEmbedding(text: String) -> [Float] { [0.1, 0.2] }
        func generateEmbeddings(texts: [String]) -> [[Float]] { texts.map { _ in [0.1] } }
        func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "embed-v1", attributes: [:]) }
    }

    func testEmbeddingConnectorCanBeRegisteredAndRetrieved() throws {
        let connector = FakeEmbeddingConnector()
        let kernel = CortexKernel.builder()
            .addEmbeddingConnector(connector)
            .build()

        let retrieved = kernel.getEmbeddingConnector()
        XCTAssertNotNil(retrieved)
        
        let required = try kernel.getRequiredEmbeddingConnector()
        XCTAssertEqual(required.generateEmbedding(text: "test"), [0.1, 0.2])
    }

    func testEmbeddingConnectorRegistrationViaDSL() {
        let connector = FakeEmbeddingConnector()
        let kernel = Kernel { builder in
            builder.addEmbeddingConnector(connector)
        }

        XCTAssertNotNil(kernel.getEmbeddingConnector())
    }
}
