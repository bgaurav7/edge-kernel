package com.cortexswarm.cortexkernel.kernel

import com.cortexswarm.cortexkernel.connectors.EmbeddingConnector
import com.cortexswarm.cortexkernel.plugins.FunctionResult
import com.cortexswarm.cortexkernel.plugins.FunctionInvocationException
import com.cortexswarm.cortexkernel.plugins.FunctionNotFoundException
import com.cortexswarm.cortexkernel.plugins.PluginNotFoundException
import com.cortexswarm.cortexkernel.plugins.PluginRegistry

/**
 * Central orchestration kernel.
 *
 * Holds registered plugins, services, and provides the execution context for
 * [com.cortexswarm.cortexkernel.agents.ChatCompletionAgent] and function calling.
 * Analogous to Microsoft Semantic Kernel's `Kernel`.
 *
 * Use [KernelBuilder] (via [builder] or the [Kernel] DSL shorthand) to construct instances.
 */
class CortexKernel internal constructor(
    val plugins: PluginRegistry,
    val services: ServiceRegistry,
) {
    inline fun <reified T : Any> getRequiredService(id: String = ""): T =
        services.getRequired(id)

    inline fun <reified T : Any> getService(id: String = ""): T? =
        services.getOrNull(id)

    /** Returns the primary embedding connector, if registered. */
    fun getEmbeddingConnector(id: String = ""): EmbeddingConnector? =
        getService<EmbeddingConnector>(id)

    /** Returns the primary embedding connector or throws if not found. */
    fun getRequiredEmbeddingConnector(id: String = ""): EmbeddingConnector =
        getRequiredService<EmbeddingConnector>(id)

    /**
     * Looks up and invokes `pluginName.functionName` with [arguments].
     *
     * @throws [PluginNotFoundException]  if no plugin with [pluginName] is registered.
     * @throws [FunctionNotFoundException] if [functionName] is not found in the plugin.
     * @throws [FunctionInvocationException] if the handler throws unexpectedly.
     * @return [FunctionResult] from the handler (may be [FunctionResult.Error] for logical errors).
     */
    fun invokeFunction(
        pluginName: String,
        functionName: String,
        arguments: Map<String, String> = emptyMap(),
    ): FunctionResult {
        val plugin = plugins.getPlugin(pluginName)
            ?: throw PluginNotFoundException(pluginName)
        val fn = plugin.functions[functionName]
            ?: throw FunctionNotFoundException(pluginName, functionName)
        return try {
            fn.invoke(arguments)
        } catch (e: FunctionInvocationException) {
            throw e
        } catch (e: Exception) {
            throw FunctionInvocationException(
                "Invocation of '$pluginName.$functionName' failed: ${e.message}",
                cause = e,
            )
        }
    }

    companion object {
        fun builder(): KernelBuilder = KernelBuilder()
    }
}

/** Convenience DSL entry-point: `val kernel = Kernel { ... }` */
fun Kernel(block: KernelBuilder.() -> Unit = {}): CortexKernel =
    KernelBuilder().apply(block).build()
