package com.cortexswarm.cortexkernel.kernel

import com.cortexswarm.cortexkernel.connectors.*
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatCompletionConnector
import com.cortexswarm.com.cortexswarm.cortexkernel.core.EmbeddingConnector
import com.cortexswarm.com.cortexswarm.cortexkernel.core.StreamingListener
import com.cortexswarm.cortexkernel.plugins.PluginRegistry
import com.cortexswarm.cortexkernel.plugins.Plugin

class CortexKernel(
    val services: ServiceRegistry,
    val plugins: PluginRegistry,
) {
    fun <T : Any> getService(serviceClass: Class<T>): T? = services.getOrNull(serviceClass)

    inline fun <reified T : Any> getService(): T? = getService(T::class.java)

    inline fun <reified T : Any> getRequiredService(): T =
        services.getRequired(T::class.java)

    suspend fun generateEmbedding(text: String): List<Float> {
        val connector = getRequiredService<EmbeddingConnector>()
        return connector.generateEmbedding(text)
    }

    suspend fun generateEmbeddings(texts: List<String>): List<List<Float>> {
        val connector = getRequiredService<EmbeddingConnector>()
        return connector.generateEmbeddings(texts)
    }

    companion object {
        fun builder(): KernelBuilder = KernelBuilder()
    }
}
