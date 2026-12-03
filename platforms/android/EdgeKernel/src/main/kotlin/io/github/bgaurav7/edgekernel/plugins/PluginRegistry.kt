package io.github.bgaurav7.edgekernel.plugins

/**
 * Registry of [Plugin] instances indexed by name.
 *
 * Functions within each plugin are addressable by the fully-qualified key
 * `pluginName.functionName`, enabling fast lookup during tool-call dispatch (Phase 5).
 */
class PluginRegistry {
    private val plugins = mutableMapOf<String, Plugin>()

    /** Registers [plugin], replacing any previous plugin with the same name. */
    fun add(plugin: Plugin) {
        plugins[plugin.name] = plugin
    }

    /** Returns the [Plugin] registered under [name], or `null` if absent. */
    fun getPlugin(name: String): Plugin? = plugins[name]

    /**
     * Looks up a function by [pluginName] and [functionName].
     * Returns `null` if either the plugin or the function is absent.
     */
    fun getFunction(pluginName: String, functionName: String): KernelFunctionDefinition? =
        plugins[pluginName]?.functions?.get(functionName)

    /** Flat list of metadata for every function across all registered plugins. */
    fun allFunctions(): List<KernelFunctionMetadata> =
        plugins.values.flatMap { plugin -> plugin.functions.values.map { it.metadata } }

    /** All registered plugins in registration order. */
    val allPlugins: List<Plugin> get() = plugins.values.toList()

    /** `true` when no plugins have been registered. */
    val isEmpty: Boolean get() = plugins.isEmpty()
}
