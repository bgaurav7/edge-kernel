import Foundation

/// Central orchestration kernel.
///
/// Holds registered plugins and services and provides the execution context for
/// ``ChatCompletionAgent`` and function calling. Analogous to Microsoft Semantic
/// Kernel's `Kernel`.
///
/// Use ``KernelBuilder`` (or the ``Kernel(_:)`` DSL shorthand) to construct instances.
public final class CortexKernel {
    public let plugins: PluginRegistry
    public let services: ServiceRegistry

    internal init(plugins: PluginRegistry, services: ServiceRegistry) {
        self.plugins = plugins
        self.services = services
    }

    // TODO(MVP): execution context, event hooks, function invocation pipeline
}

/// Convenience DSL: `let kernel = Kernel { ... }`
public func Kernel(_ configure: (KernelBuilder) -> Void = { _ in }) -> CortexKernel {
    let builder = KernelBuilder()
    configure(builder)
    return builder.build()
}
