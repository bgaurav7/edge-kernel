/// Thrown when a requested function name is not found within a registered plugin.
public struct FunctionNotFoundError: Error, Sendable {
    public let pluginName: String
    public let functionName: String
    public var localizedDescription: String {
        "Function '\(functionName)' not found in plugin '\(pluginName)'."
    }
    public init(pluginName: String, functionName: String) {
        self.pluginName = pluginName
        self.functionName = functionName
    }
}
