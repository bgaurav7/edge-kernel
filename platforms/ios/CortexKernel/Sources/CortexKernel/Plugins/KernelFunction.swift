import Foundation

/// Metadata describing a single kernel function exposed to the LLM for tool calling.
///
/// On iOS, Swift reflection cannot read custom annotations at runtime, so function
/// metadata is registered explicitly via ``PluginRegistry/add(_:functions:)``.
public struct KernelFunctionMetadata {
    /// Fully-qualified name in the form `pluginName.functionName`.
    public let fullyQualifiedName: String
    public let pluginName: String
    public let name: String
    public let description: String
    public let parameters: [KernelParameterMetadata]

    public init(
        pluginName: String,
        name: String,
        description: String,
        parameters: [KernelParameterMetadata] = []
    ) {
        self.pluginName = pluginName
        self.name = name
        self.fullyQualifiedName = "\(pluginName).\(name)"
        self.description = description
        self.parameters = parameters
    }
}

/// Metadata for a single parameter of a kernel function.
public struct KernelParameterMetadata {
    public let name: String
    public let description: String
    public let isRequired: Bool

    public init(name: String, description: String, isRequired: Bool = true) {
        self.name = name
        self.description = description
        self.isRequired = isRequired
    }
}
