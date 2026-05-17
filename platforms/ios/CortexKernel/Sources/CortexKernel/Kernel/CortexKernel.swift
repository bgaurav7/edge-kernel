import Foundation
import CortexKernelCore

public final class CortexKernel: @unchecked Sendable {
    private let services: ServiceRegistry
    public let plugins: PluginRegistry

    public init(services: ServiceRegistry, plugins: PluginRegistry) {
        self.services = services
        self.plugins = plugins
    }

    public static func builder() -> KernelBuilder {
        KernelBuilder()
    }

    public func getService<T>(_ type: T.Type) -> T? {
        services.getOrNil(type)
    }

    public func getRequiredService<T>(_ type: T.Type) throws -> T {
        try services.getRequired(type)
    }

    public func generateEmbedding(text: String) async throws -> [Float] {
        let connector: any EmbeddingConnector = try getRequiredService(EmbeddingConnector.self)
        return try await connector.generateEmbedding(text: text)
    }

    public func generateEmbeddings(texts: [String]) async throws -> [[Float]] {
        let connector: any EmbeddingConnector = try getRequiredService(EmbeddingConnector.self)
        return try await connector.generateEmbeddings(texts: texts)
    }
}
