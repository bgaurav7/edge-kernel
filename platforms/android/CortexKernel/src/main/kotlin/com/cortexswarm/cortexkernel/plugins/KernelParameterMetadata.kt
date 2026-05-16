package com.cortexswarm.cortexkernel.plugins

/**
 * Describes a single parameter of a [KernelFunctionDefinition].
 *
 * Used by the LLM tool-schema builder (Phase 5) and by the UI to generate
 * labelled input fields automatically from a function's parameter list.
 *
 * @param name        Parameter name matching the key expected in the arguments map.
 * @param description Human-readable hint shown to the LLM and in the developer UI.
 * @param isRequired  Whether the LLM must supply this parameter.
 */
data class KernelParameterMetadata(
    val name: String,
    val description: String = "",
    val isRequired: Boolean = true,
)
