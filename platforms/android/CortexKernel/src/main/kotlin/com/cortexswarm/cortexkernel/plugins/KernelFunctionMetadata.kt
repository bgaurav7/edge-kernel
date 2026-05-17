package com.cortexswarm.cortexkernel.plugins

/**
 * Describes a single callable function exposed by a [Plugin].
 */
data class KernelFunctionMetadata(
    val pluginName: String,
    val name: String,
    val description: String = "",
    val parameters: List<KernelParameterMetadata> = emptyList(),
    val returnDescription: String = "",
) {
    val fullyQualifiedName: String get() = "$pluginName.$name"
}
