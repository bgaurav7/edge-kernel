/// A named, invokable function registered inside a ``Plugin``.
///
/// Handlers receive a `[String: String]` of arguments (keyed by parameter name)
/// and return a ``FunctionResult``. Handlers may throw; exceptions are caught by
/// ``CortexKernel/invokeFunction(_:_:arguments:)`` and wrapped in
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

    public init(
        pluginName: String,
        name: String,
        description: String = "",
        parameters: [KernelParameterMetadata] = []
    ) {
        self.pluginName = pluginName
        self.name = name
        self.fullyQualifiedName = "\(pluginName).\(name)"
        self.description = description
        self.parameters = parameters
    }
}

/// Describes a single parameter of a kernel function.
public struct KernelParameterMetadata: Sendable {
    public let name: String
    public let description: String
    public let isRequired: Bool

    public init(name: String, description: String = "", isRequired: Bool = true) {
        self.name = name
        self.description = description
        self.isRequired = isRequired
    }
}
