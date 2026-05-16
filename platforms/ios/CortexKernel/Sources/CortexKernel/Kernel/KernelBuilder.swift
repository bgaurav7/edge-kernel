import Foundation

/// Fluent builder for ``CortexKernel``.
///
/// Register plugins, services, and connectors here before calling ``build()``.
public final class KernelBuilder {
    private let pluginRegistry = PluginRegistry()
    private let serviceRegistry = ServiceRegistry()

    public init() {}

    // TODO(MVP): addPlugin(_:), withService(_:), withChatCompletion(_:) DSL methods

    public func build() -> CortexKernel {
        CortexKernel(plugins: pluginRegistry, services: serviceRegistry)
    }
}
