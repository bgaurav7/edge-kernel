package com.cortexswarm.cortexkernel.kernel

import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.plugins.Plugin
import com.cortexswarm.cortexkernel.plugins.PluginRegistry

/**
 * Fluent builder for [CortexKernel].
 *
 * Register plugins, services, and connectors here before calling [build].
 */
class KernelBuilder {
    private val pluginRegistry = PluginRegistry()
    private val serviceRegistry = ServiceRegistry()

    fun addConnector(connector: ChatCompletionConnector, id: String = ""): KernelBuilder {
        serviceRegistry.register(ChatCompletionConnector::class.java, connector, id)
        return this
    }

    fun <T : Any> addService(type: Class<T>, instance: T, id: String = ""): KernelBuilder {
        serviceRegistry.register(type, instance, id)
        return this
    }

    inline fun <reified T : Any> addService(instance: T, id: String = ""): KernelBuilder =
        addService(T::class.java, instance, id)

    /** Registers [plugin] so its functions are callable via [CortexKernel.invokeFunction]. */
    fun addPlugin(plugin: Plugin): KernelBuilder {
        pluginRegistry.add(plugin)
        return this
    }

    fun build(): CortexKernel = CortexKernel(
        plugins = pluginRegistry,
        services = serviceRegistry,
    )
}
