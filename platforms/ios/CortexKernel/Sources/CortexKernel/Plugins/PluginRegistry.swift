/// Registry of ``Plugin`` instances indexed by name.
///
/// Functions within each plugin are addressable by fully-qualified key
/// `pluginName.functionName`, enabling fast lookup during tool-call dispatch (Phase 5).
public final class PluginRegistry: @unchecked Sendable {
    private var plugins: [String: Plugin] = [:]

    public init() {}

    /// Registers [plugin], replacing any previous plugin with the same name.
    public func add(_ plugin: Plugin) {
        plugins[plugin.name] = plugin
    }

    /// Returns the plugin registered under [name], or `nil` if absent.
    public func getPlugin(named name: String) -> Plugin? { plugins[name] }

    /// Looks up a function by [pluginName] and [functionName].
    public func getFunction(pluginName: String, functionName: String) -> KernelFunctionDefinition? {
        plugins[pluginName]?.functions[functionName]
    }

    /// Flat list of metadata for every function across all registered plugins.
    public var allFunctions: [KernelFunctionMetadata] {
        plugins.values.flatMap { plugin in plugin.functions.values.map { $0.metadata } }
    }

    /// All registered plugins.
    public var allPlugins: [Plugin] { Array(plugins.values) }

    /// `true` when no plugins have been registered.
    public var isEmpty: Bool { plugins.isEmpty }
}
