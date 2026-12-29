package io.github.bgaurav7.edgekernel

import io.github.bgaurav7.edgekernel.kernel.*

import io.github.bgaurav7.edgekernel.connectors.*
import io.github.bgaurav7.edgekernel.connectors.ChatCompletionConnector
import io.github.bgaurav7.edgekernel.connectors.EmbeddingConnector
import io.github.bgaurav7.edgekernel.connectors.StreamingListener
import io.github.bgaurav7.edgekernel.plugins.PluginRegistry
import io.github.bgaurav7.edgekernel.plugins.Plugin
import io.github.bgaurav7.edgekernel.plugins.FunctionFilter
import io.github.bgaurav7.edgekernel.agents.InvokeFilter

class Kernel(
    val services: ServiceRegistry,
    val plugins: PluginRegistry,
    val functionFilters: List<FunctionFilter> = emptyList(),
    val invokeFilters: List<InvokeFilter> = emptyList(),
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
