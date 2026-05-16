import Foundation

/// Thread-safe registry of ``KernelPlugin`` instances and their ``KernelFunctionMetadata``.
///
/// Functions are indexed by fully-qualified name (`pluginName.functionName`) for
/// fast tool-call dispatch inside the auto function-calling loop.
public final class PluginRegistry {
    private var plugins: [String: any KernelPlugin] = [:]
    private var functions: [String: KernelFunctionMetadata] = [:]

    public init() {}

    // TODO(MVP): add(_:functions:), get(name:), allFunctions: [KernelFunctionMetadata]
    // TODO(MVP): invoke(functionName:arguments:) -> KernelFunctionResult
}
