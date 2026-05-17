/// A named, invokable function registered inside a ``Plugin``.
///
/// Handlers receive a `[String: String]` of arguments (keyed by parameter name)
/// and return a ``FunctionResult``. Handlers may throw; exceptions are caught by
/// ``PluginRegistry/getFunction(pluginName:functionName:)`` and wrapped in
/// ``FunctionInvocationError``.
///
/// ```swift
/// let fn = KernelFunctionDefinition(
///     metadata: KernelFunctionMetadata(pluginName: "Echo", name: "echo",
///                                      description: "Returns input unchanged"),
///     handler: { args in .success(args["text"] ?? "") }
/// )
/// ```
public final class KernelFunctionDefinition: @unchecked Sendable {
    public let metadata: KernelFunctionMetadata
    private let handler: ([String: String]) throws -> FunctionResult

    public init(
        metadata: KernelFunctionMetadata,
        handler: @escaping ([String: String]) throws -> FunctionResult
    ) {
        self.metadata = metadata
        self.handler = handler
    }

    /// Executes the handler with [arguments].
    public func invoke(arguments: [String: String] = [:]) throws -> FunctionResult {
        try handler(arguments)
    }
}

// MARK: - Metadata types

/// Describes a single callable function exposed by a ``Plugin``.
public struct KernelFunctionMetadata: Sendable {
    /// Fully-qualified identifier: `pluginName.functionName`.
    public let fullyQualifiedName: String
    public let pluginName: String
    public let name: String
    public let description: String
    public let parameters: [KernelParameterMetadata]
    public let returnDescription: String

    public init(
        pluginName: String,
        name: String,
        description: String = "",
        parameters: [KernelParameterMetadata] = [],
        returnDescription: String = ""
    ) {
        self.pluginName = pluginName
        self.name = name
        self.fullyQualifiedName = "\(pluginName).\(name)"
        self.description = description
        self.parameters = parameters
        self.returnDescription = returnDescription
    }
}

/// Describes a single parameter of a kernel function.
public struct KernelParameterMetadata: Sendable {
    public let name: String
    public let description: String
    public let isRequired: Bool
    public let enumValues: [String]

    public init(
        name: String,
        description: String = "",
        isRequired: Bool = true,
        enumValues: [String] = []
    ) {
        self.name = name
        self.description = description
        self.isRequired = isRequired
        self.enumValues = enumValues
    }
}

// MARK: - Convenience DSL

/// Creates a ``KernelFunctionDefinition`` without manually constructing ``KernelFunctionMetadata``.
///
/// Mirrors the Kotlin `kernelFunction(name:description:parameters:handler:)` DSL so that
/// plugin definitions read identically on both platforms. The `pluginName` is stamped
/// automatically when the function is added to a ``Plugin`` via
/// ``Plugin/addFunction(_:)``.
///
/// ```swift
/// let fn = kernelFunction(
///     name: "getForecast",
///     description: "Returns the current weather for a city",
///     parameters: [KernelParameterMetadata(name: "city", description: "City name")]
/// ) { args in
///     .success("Sunny, 28°C in \(args["city"] ?? "?")")
/// }
///
/// let plugin = Plugin.builder("Weather", "Provides weather data")
///     .addFunction(fn)
/// ```
public func kernelFunction(
    name: String,
    description: String = "",
    parameters: [KernelParameterMetadata] = [],
    handler: @escaping ([String: String]) throws -> FunctionResult
) -> KernelFunctionDefinition {
    KernelFunctionDefinition(
        metadata: KernelFunctionMetadata(
            pluginName: "",
            name: name,
            description: description,
            parameters: parameters
        ),
        handler: handler
    )
}
