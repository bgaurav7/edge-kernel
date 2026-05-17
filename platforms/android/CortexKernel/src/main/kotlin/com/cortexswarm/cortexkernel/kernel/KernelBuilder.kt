package com.cortexswarm.cortexkernel.kernel

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatCompletionConnector
import com.cortexswarm.com.cortexswarm.cortexkernel.core.EmbeddingConnector
import com.cortexswarm.cortexkernel.plugins.PluginRegistry
import com.cortexswarm.cortexkernel.plugins.Plugin

class KernelBuilder {
    private val services = ServiceRegistry()
    private val plugins = PluginRegistry()

    fun withChatCompletion(connector: ChatCompletionConnector): KernelBuilder {
        services.register(ChatCompletionConnector::class.java, connector)
        return this
    }

    fun withEmbeddings(connector: EmbeddingConnector): KernelBuilder {
        services.register(EmbeddingConnector::class.java, connector)
        return this
    }

    fun withPlugin(plugin: Plugin): KernelBuilder {
        plugins.add(plugin)
        return this
    }

    fun build(): CortexKernel {
        return CortexKernel(services, plugins)
    }
}
