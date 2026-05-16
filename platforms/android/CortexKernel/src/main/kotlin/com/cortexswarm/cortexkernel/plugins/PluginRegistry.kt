package com.cortexswarm.cortexkernel.plugins

/**
 * Thread-safe registry of [KernelPlugin]-annotated objects and their [KernelFunction]s.
 *
 * Plugins are indexed by name; functions within a plugin are indexed by their
 * fully-qualified name (`pluginName.functionName`) for fast tool-call dispatch.
 */
class PluginRegistry {
    private val plugins = mutableMapOf<String, Any>()

    // TODO(MVP): add(plugin: Any), get(name: String), getFunctions(): List<KernelFunctionMetadata>
    // TODO(MVP): reflection-based scan of @KernelPlugin / @KernelFunction on add()
}
