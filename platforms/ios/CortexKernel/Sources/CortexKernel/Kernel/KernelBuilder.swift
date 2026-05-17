/// Fluent builder for ``CortexKernel``.
///
/// Register connectors and services here before calling ``build()``.
public final class KernelBuilder {
    private let pluginRegistry = PluginRegistry()
    private let serviceRegistry = ServiceRegistry()

    public init() {}

    @discardableResult
    public func addChatCompletionConnector(_ connector: any ChatCompletionConnector, id: String = "") -> KernelBuilder {
        serviceRegistry.register(
            (any ChatCompletionConnector).self,
            instance: connector,
            id: id
        )
        return self
    }

    @discardableResult
    public func addEmbeddingConnector(_ connector: any EmbeddingConnector, id: String = "") -> KernelBuilder {
        serviceRegistry.register(
            (any EmbeddingConnector).self,
            instance: connector,
            id: id
        )
        return self
    }

    @discardableResult
    public func addService<T>(_ type: T.Type = T.self, instance: T, id: String = "") -> KernelBuilder {
        serviceRegistry.register(type, instance: instance, id: id)
        return self
    }

    /// Registers [plugin] so its functions are callable via ``CortexKernel/invokeFunction(_:_:arguments:)``.
    @discardableResult
    public func addPlugin(_ plugin: Plugin) -> KernelBuilder {
        pluginRegistry.add(plugin)
        return self
    }

    public func build() -> CortexKernel {
        CortexKernel(plugins: pluginRegistry, services: serviceRegistry)
    }
}
