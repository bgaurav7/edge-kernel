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

    /// Returns the primary embedding connector, if registered.
    public func getEmbeddingConnector(id: String = "") -> (any EmbeddingConnector)? {
        getService((any EmbeddingConnector).self, id: id)
    }

    /// Returns the primary embedding connector or throws if not found.
    public func getRequiredEmbeddingConnector(id: String = "") throws -> any EmbeddingConnector {
        try getRequiredService((any EmbeddingConnector).self, id: id)
    }

    /// Looks up and invokes `pluginName.functionName` with `arguments`.
    ///
    /// - Throws: ``PluginNotFoundError`` if no plugin with `pluginName` is registered.
    /// - Throws: ``FunctionNotFoundError`` if `functionName` is absent in the plugin.
    /// - Throws: ``FunctionInvocationError`` if the handler throws unexpectedly.
    /// - Returns: ``FunctionResult`` from the handler (may be `.failure` for logical errors).
    public func invokeFunction(
        _ pluginName: String,
        _ functionName: String,
        arguments: [String: String] = [:]
    ) throws -> FunctionResult {
        guard let plugin = plugins.getPlugin(named: pluginName) else {
            throw PluginNotFoundError(pluginName: pluginName)
        }
        guard let fn = plugin.functions[functionName] else {
            throw FunctionNotFoundError(pluginName: pluginName, functionName: functionName)
        }
        do {
            return try fn.invoke(arguments: arguments)
        } catch let e as FunctionInvocationError {
            throw e
        } catch {
            throw FunctionInvocationError(
                message: "Invocation of '\(pluginName).\(functionName)' failed: \(error.localizedDescription)",
                underlyingError: error
            )
        }
    }

    public static func builder() -> KernelBuilder { KernelBuilder() }
}

/// Convenience DSL: `let kernel = Kernel { ... }`
public func Kernel(_ configure: (KernelBuilder) -> Void = { _ in }) -> CortexKernel {
    let builder = KernelBuilder()
    configure(builder)
    return builder.build()
}
