package com.cortexswarm.cortexkernel.connectors

/**
 * JSON-Schema-compatible description of one parameter within a [ToolDefinition].
 *
 * @param name        Parameter name expected as a key in the model's arguments map.
 * @param description Human-readable hint forwarded to the model.
 * @param isRequired  Whether the model must supply this parameter.
 */
data class ToolParameterSchema(
    val name: String,
    val description: String = "",
    val isRequired: Boolean = true,
)

/**
 * Schema for a single callable tool exposed to the model.
 *
 * Built automatically from [com.cortexswarm.cortexkernel.plugins.KernelFunctionMetadata]
 * by [com.cortexswarm.cortexkernel.planning.AutoFunctionCalling] and injected into
 * [ExecutionSettings.tools] before each completion request.
 *
 * @param name        Fully-qualified identifier: `PluginName.functionName`.
 * @param description Sent verbatim in the model's tool-schema payload.
 * @param parameters  Ordered parameter descriptors.
 */
data class ToolDefinition(
    val name: String,
    val description: String = "",
    val parameters: List<ToolParameterSchema> = emptyList(),
)
