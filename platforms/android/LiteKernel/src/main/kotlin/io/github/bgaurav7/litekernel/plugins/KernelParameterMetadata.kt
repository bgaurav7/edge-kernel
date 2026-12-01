package io.github.bgaurav7.litekernel.plugins

/**
 * Describes a single parameter of a [KernelFunctionDefinition].
 */
data class KernelParameterMetadata(
    val name: String,
    val description: String = "",
    val isRequired: Boolean = true,
    val enumValues: List<String> = emptyList(),
)
