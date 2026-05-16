/// A named, self-contained collection of ``KernelFunctionDefinition``s.
///
/// Plugins are registered with ``KernelBuilder/addPlugin(_:)`` and invoked
/// through ``CortexKernel/invokeFunction(_:_:arguments:)``.
///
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

    /// Adds [fn] to this plugin, re-stamping its metadata with the plugin name.
    @discardableResult
    public func addFunction(_ fn: KernelFunctionDefinition) -> Plugin {
        let stamped = KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(
                pluginName: name,
                name: fn.metadata.name,
                description: fn.metadata.description,
                parameters: fn.metadata.parameters
            ),
            handler: fn.invoke
        )
        functions[stamped.metadata.name] = stamped
        return self
    }
}
