/// Central orchestration kernel.
///
/// Holds registered plugins and services and provides the execution context for
/// ``ChatCompletionAgent`` and function calling. Analogous to Microsoft Semantic
/// Kernel's `Kernel`.
///
/// Use ``builder()`` (or the ``Kernel(_:)`` DSL shorthand) to construct instances.
public final class CortexKernel {
    public let plugins: PluginRegistry
    public let services: ServiceRegistry

    internal init(plugins: PluginRegistry, services: ServiceRegistry) {
        self.plugins = plugins
        self.services = services
    }

    public func getRequiredService<T>(_ type: T.Type = T.self, id: String = "") throws -> T {
        try services.getRequired(type, id: id)
    }

    public func getService<T>(_ type: T.Type = T.self, id: String = "") -> T? {
        services.getOrNil(type, id: id)
    }

    public static func builder() -> KernelBuilder { KernelBuilder() }
}

/// Convenience DSL: `let kernel = Kernel { ... }`
public func Kernel(_ configure: (KernelBuilder) -> Void = { _ in }) -> CortexKernel {
    let builder = KernelBuilder()
    configure(builder)
    return builder.build()
}
