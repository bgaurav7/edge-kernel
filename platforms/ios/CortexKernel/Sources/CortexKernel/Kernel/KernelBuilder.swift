import Foundation
import CortexKernelCore

public final class KernelBuilder: @unchecked Sendable {
    private let services = ServiceRegistry()
    private let plugins = PluginRegistry()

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
    public func withPlugin(_ plugin: Plugin) -> KernelBuilder {
        plugins.add(plugin)
        return self
    }

    public func build() -> CortexKernel {
        CortexKernel(services: services, plugins: plugins)
    }
}
