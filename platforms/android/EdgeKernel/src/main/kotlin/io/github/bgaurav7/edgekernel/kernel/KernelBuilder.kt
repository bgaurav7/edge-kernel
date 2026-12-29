package io.github.bgaurav7.edgekernel.kernel

import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.connectors.ChatCompletionConnector
import io.github.bgaurav7.edgekernel.connectors.EmbeddingConnector
import io.github.bgaurav7.edgekernel.connectors.MemoryStore
import io.github.bgaurav7.edgekernel.plugins.PluginRegistry
import io.github.bgaurav7.edgekernel.plugins.Plugin
import io.github.bgaurav7.edgekernel.plugins.FunctionFilter
import io.github.bgaurav7.edgekernel.agents.InvokeFilter

class KernelBuilder {
    private val services = ServiceRegistry()
    private val plugins = PluginRegistry()
    private val pluginNames = mutableSetOf<String>()
    private val functionFilters = mutableListOf<FunctionFilter>()
    private val invokeFilters = mutableListOf<InvokeFilter>()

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

    fun withFunctionFilter(filter: FunctionFilter): KernelBuilder {
        functionFilters.add(filter)
        return this
    }

    fun withInvokeFilter(filter: InvokeFilter): KernelBuilder {
        invokeFilters.add(filter)
        return this
    }

    /**
     * @param allowMissingChatCompletion When true, builds without a [ChatCompletionConnector]
     *   (e.g. embedding-only kernels).
     */
    fun build(allowMissingChatCompletion: Boolean = false): Kernel {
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
        return Kernel(services, plugins, functionFilters.toList(), invokeFilters.toList())
    }
}
