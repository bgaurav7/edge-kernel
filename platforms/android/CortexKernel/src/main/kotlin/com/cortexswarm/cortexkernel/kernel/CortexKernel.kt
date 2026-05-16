package com.cortexswarm.cortexkernel.kernel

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

    companion object {
        fun builder(): KernelBuilder = KernelBuilder()
    }
}

/** Convenience DSL entry-point: `val kernel = Kernel { ... }` */
fun Kernel(block: KernelBuilder.() -> Unit = {}): CortexKernel =
    KernelBuilder().apply(block).build()
