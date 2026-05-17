package com.cortexswarm.cortexkernel.plugins

import com.cortexswarm.cortexkernel.kernel.CortexKernel

/**
 * A named, invokable function registered inside a [Plugin].
 */
class KernelFunctionDefinition internal constructor(
    val metadata: KernelFunctionMetadata,
    private val handler: (arguments: Map<String, String>) -> FunctionResult,
) {
    fun invoke(arguments: Map<String, String> = emptyMap()): FunctionResult =
        handler(arguments)
}

/** DSL shorthand for creating a [KernelFunctionDefinition]. */
fun kernelFunction(
    name: String,
    description: String = "",
    parameters: List<KernelParameterMetadata> = emptyList(),
    returnDescription: String = "",
    handler: (arguments: Map<String, String>) -> FunctionResult,
): KernelFunctionDefinition = KernelFunctionDefinition(
    metadata = KernelFunctionMetadata(
        pluginName = "",
        name = name,
        description = description,
        parameters = parameters,
        returnDescription = returnDescription,
    ),
    handler = handler,
)
