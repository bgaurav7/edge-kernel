import Foundation
import EdgeKernelCoreKit

public final class KernelBuilder: @unchecked Sendable {
    private let services = ServiceRegistry()
    private let plugins = PluginRegistry()
    private var pluginNames = Set<String>()
    private var functionFilters: [FunctionFilter] = []
    private var invokeFilters: [InvokeFilter] = []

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

    @discardableResult
    public func withFunctionFilter(_ filter: @escaping FunctionFilter) -> KernelBuilder {
        functionFilters.append(filter)
        return self
    }

    @discardableResult
    public func withInvokeFilter(_ filter: @escaping InvokeFilter) -> KernelBuilder {
        invokeFilters.append(filter)
        return self
    }

    /// - Parameter allowMissingChatCompletion: When true, builds without a chat connector (e.g. embedding-only kernels).
    public func build(allowMissingChatCompletion: Bool = false) throws -> Kernel {
        if !allowMissingChatCompletion,
           services.getOrNil(ChatCompletionConnector.self) == nil {
            throw KernelConfigurationError(
                """
                No ChatCompletionConnector registered.
                Call KernelBuilder.withChatCompletion(...) before build().
                """
            )
        }
        return Kernel(services: services, plugins: plugins, functionFilters: functionFilters, invokeFilters: invokeFilters)
    }
}
