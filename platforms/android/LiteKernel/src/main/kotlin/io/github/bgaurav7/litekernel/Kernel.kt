package io.github.bgaurav7.litekernel

import io.github.bgaurav7.litekernel.kernel.*

import io.github.bgaurav7.litekernel.connectors.*
import io.github.bgaurav7.litekernel.connectors.ChatCompletionConnector
import io.github.bgaurav7.litekernel.connectors.EmbeddingConnector
import io.github.bgaurav7.litekernel.connectors.StreamingListener
import io.github.bgaurav7.litekernel.plugins.PluginRegistry
import io.github.bgaurav7.litekernel.plugins.Plugin

class Kernel(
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
