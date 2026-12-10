import Foundation
import EdgeKernelCoreKit

public final class Kernel: @unchecked Sendable {
    private let services: ServiceRegistry
    public let plugins: PluginRegistry
    public let functionFilters: [FunctionFilter]
    public let invokeFilters: [InvokeFilter]

    public init(services: ServiceRegistry, plugins: PluginRegistry, functionFilters: [FunctionFilter] = [], invokeFilters: [InvokeFilter] = []) {
        self.services = services
        self.plugins = plugins
        self.functionFilters = functionFilters
        self.invokeFilters = invokeFilters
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
