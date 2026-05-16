/// Thrown when a requested plugin name is not found in the ``PluginRegistry``.
public struct PluginNotFoundError: Error, Sendable {
    public let pluginName: String
    public var localizedDescription: String {
        "Plugin '\(pluginName)' is not registered in the kernel."
    }
    public init(pluginName: String) { self.pluginName = pluginName }
}
