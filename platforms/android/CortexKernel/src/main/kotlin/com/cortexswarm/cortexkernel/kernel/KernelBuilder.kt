package com.cortexswarm.cortexkernel.kernel

import com.cortexswarm.cortexkernel.plugins.PluginRegistry

/**
 * Fluent builder for [CortexKernel].
 *
 * Register plugins, services, and connectors here before calling [build].
 */
class KernelBuilder {
    private val pluginRegistry = PluginRegistry()
    private val serviceRegistry = ServiceRegistry()

    // TODO(MVP): addPlugin(), withService(), withChatCompletion() DSL methods

    fun build(): CortexKernel = CortexKernel(
        plugins = pluginRegistry,
        services = serviceRegistry,
    )
}
