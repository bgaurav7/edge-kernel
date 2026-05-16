package com.cortexswarm.cortexkernel.plugins

/**
 * Describes a single callable function exposed by a [Plugin].
 *
 * Metadata is used to build LLM tool schemas (Phase 5) and to populate the
 * developer-facing Plugins UI without executing the function.
 *
 * @param pluginName            Name of the owning plugin.
 * @param name                  Function name, unique within the plugin.
 * @param description           Human-readable description sent to the LLM.
 * @param parameters            Ordered list of parameter descriptors.
 */
data class KernelFunctionMetadata(
    val pluginName: String,
    val name: String,
    val description: String = "",
    val parameters: List<KernelParameterMetadata> = emptyList(),
) {
    /** Fully-qualified identifier in the form `pluginName.functionName`. */
    val fullyQualifiedName: String get() = "$pluginName.$name"
}
