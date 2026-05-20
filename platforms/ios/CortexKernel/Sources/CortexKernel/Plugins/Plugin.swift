/// A named, self-contained collection of ``KernelFunctionDefinition``s.
///
/// Plugins are registered with ``KernelBuilder/withPlugin(_:)`` and functions are
/// looked up via ``PluginRegistry/getFunction(pluginName:functionName:)`` then invoked on
/// ``KernelFunctionDefinition``.
///
/// Use ``builder(_:_:)`` for a style that mirrors the Kotlin `Plugin.builder(…)` DSL:
/// ```swift
/// let plugin = Plugin.builder("Weather", "Provides weather data")
///     .addFunction(kernelFunction(name: "getForecast",
///                                 description: "Returns the weather forecast",
///                                 parameters: [KernelParameterMetadata(name: "city", description: "City name")]
///     ) { args in .success("Sunny in \(args["city"] ?? "?")") })
/// ```
///
/// Or use the direct initialiser:
/// ```swift
/// let plugin = Plugin(name: "Weather", description: "Provides weather data")
///     .addFunction(KernelFunctionDefinition(
///         metadata: KernelFunctionMetadata(pluginName: "Weather", name: "getForecast",
///                                          description: "Returns the weather forecast"),
///         handler: { args in .success("Sunny in \(args["city"] ?? "?")") }
///     ))
/// ```
public final class Plugin {
    public let name: String
    public let description: String
    private(set) var functions: [String: KernelFunctionDefinition] = [:]

    public init(name: String, description: String = "") {
        self.name = name
        self.description = description
    }

    /// Convenience factory that mirrors the Kotlin `Plugin.builder(name, description)` DSL.
    ///
    /// Returns a new `Plugin` instance. Functions are chained with ``addFunction(_:)``.
    /// ```swift
    /// let plugin = Plugin.builder("Weather", "Provides weather data")
    ///     .addFunction(kernelFunction(name: "getForecast", …) { … })
    /// ```
    public static func builder(_ name: String, _ description: String = "") -> Plugin {
        Plugin(name: name, description: description)
    }

    /// Adds [fn] to this plugin, re-stamping its metadata with the plugin name.
    @discardableResult
    public func addFunction(_ fn: KernelFunctionDefinition) -> Plugin {
        let stamped = KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(
                pluginName: name,
                name: fn.metadata.name,
                description: fn.metadata.description,
                parameters: fn.metadata.parameters,
                returnDescription: fn.metadata.returnDescription
            ),
            handler: fn.invoke
        )
        functions[stamped.metadata.name] = stamped
        return self
    }

    /// Builder terminal for parity with Kotlin.
    public func build() -> Plugin {
        self
    }
}
