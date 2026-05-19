import Foundation
import CortexKernelCore

public final class KernelBuilder: @unchecked Sendable {
    private let services = ServiceRegistry()
    private let plugins = PluginRegistry()
    private var pluginNames = Set<String>()

    public init() {}

    @discardableResult
    public func withChatCompletion(_ connector: any ChatCompletionConnector) -> KernelBuilder {
        services.register(ChatCompletionConnector.self, instance: connector)
        return self
    }

    @discardableResult
    public func withEmbeddings(_ connector: any EmbeddingConnector) -> KernelBuilder {
        services.register(EmbeddingConnector.self, instance: connector)
        return self
    }

    @discardableResult
    public func withMemory(_ store: any MemoryStore) -> KernelBuilder {
        services.register(MemoryStore.self, instance: store)
        return self
    }

    @discardableResult
    public func withPlugin(_ plugin: Plugin) throws -> KernelBuilder {
        guard pluginNames.insert(plugin.name).inserted else {
            throw KernelConfigurationError(
                "Duplicate plugin name '\(plugin.name)'. Each plugin must have a unique name."
            )
        }
        plugins.add(plugin)
        return self
    }

    /// - Parameter allowMissingChatCompletion: When true, builds without a chat connector (e.g. embedding-only kernels).
    public func build(allowMissingChatCompletion: Bool = false) throws -> CortexKernel {
        if !allowMissingChatCompletion,
           services.getOrNil(ChatCompletionConnector.self) == nil {
            throw KernelConfigurationError(
                """
                No ChatCompletionConnector registered.
                Call KernelBuilder.withChatCompletion(...) before build().
                """
            )
        }
        return CortexKernel(services: services, plugins: plugins)
    }
}
