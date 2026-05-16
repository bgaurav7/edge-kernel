package com.cortexswarm.cortexkernel.kernel

import com.cortexswarm.cortexkernel.plugins.PluginRegistry

/**
 * Central orchestration kernel.
 *
 * Holds registered plugins, services, and provides the execution context for
 * [com.cortexswarm.cortexkernel.agents.ChatCompletionAgent] and function calling.
 * Analogous to Microsoft Semantic Kernel's `Kernel`.
 *
 * Use [KernelBuilder] (or the [Kernel] DSL shorthand) to construct instances.
 */
class CortexKernel internal constructor(
    val plugins: PluginRegistry,
    val services: ServiceRegistry,
) {
    // TODO(MVP): execution context, event hooks, function invocation pipeline
}

/** Convenience DSL entry-point: `val kernel = Kernel { ... }` */
fun Kernel(block: KernelBuilder.() -> Unit = {}): CortexKernel =
    KernelBuilder().apply(block).build()
