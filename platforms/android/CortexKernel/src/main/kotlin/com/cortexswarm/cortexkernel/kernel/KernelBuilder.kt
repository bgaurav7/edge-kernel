package com.cortexswarm.cortexkernel.kernel

import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.EmbeddingConnector
import com.cortexswarm.cortexkernel.connectors.MemoryStore
import com.cortexswarm.cortexkernel.plugins.PluginRegistry
import com.cortexswarm.cortexkernel.plugins.Plugin

class KernelBuilder {
    private val services = ServiceRegistry()
    private val plugins = PluginRegistry()
    private val pluginNames = mutableSetOf<String>()

    fun withChatCompletion(connector: ChatCompletionConnector): KernelBuilder {
        services.register(ChatCompletionConnector::class.java, connector)
        return this
    }

    fun withEmbeddings(connector: EmbeddingConnector): KernelBuilder {
        services.register(EmbeddingConnector::class.java, connector)
        return this
    }

    fun withMemory(store: MemoryStore): KernelBuilder {
        services.register(MemoryStore::class.java, store)
        return this
    }

    fun withPlugin(plugin: Plugin): KernelBuilder {
        if (!pluginNames.add(plugin.name)) {
            throw KernelConfigurationException(
                "Duplicate plugin name '${plugin.name}'. Each plugin must have a unique name."
            )
        }
        plugins.add(plugin)
        return this
    }

    /**
     * @param allowMissingChatCompletion When true, builds without a [ChatCompletionConnector]
     *   (e.g. embedding-only kernels).
     */
    fun build(allowMissingChatCompletion: Boolean = false): CortexKernel {
        if (!allowMissingChatCompletion &&
            services.getOrNull(ChatCompletionConnector::class.java) == null
        ) {
            throw KernelConfigurationException(
                """
                No ChatCompletionConnector registered.
                Call KernelBuilder.withChatCompletion(...) before build().
                """.trimIndent()
            )
        }
        return CortexKernel(services, plugins)
    }
}
