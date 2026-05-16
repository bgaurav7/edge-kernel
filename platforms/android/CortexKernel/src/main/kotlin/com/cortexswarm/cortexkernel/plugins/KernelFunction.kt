package com.cortexswarm.cortexkernel.plugins

/**
 * A named, invokable function registered inside a [Plugin].
 *
 * Handlers receive a `Map<String, String>` of arguments (keyed by parameter name)
 * and return a [FunctionResult]. Throwing inside a handler is caught by
 * [com.cortexswarm.cortexkernel.kernel.CortexKernel.invokeFunction] and wrapped
 * in a [FunctionInvocationException].
 *
 * Use the [kernelFunction] top-level builder for ergonomic construction:
 *
 * ```kotlin
 * val fn = kernelFunction(
 *     name = "echo",
 *     description = "Returns input unchanged",
 *     parameters = listOf(KernelParameterMetadata("text", "Text to echo")),
 * ) { args ->
 *     FunctionResult.Success(args["text"] ?: "")
 * }
 * ```
 */
class KernelFunctionDefinition(
    val metadata: KernelFunctionMetadata,
    private val handler: (Map<String, String>) -> FunctionResult,
) {
    /** Executes the handler with the supplied [arguments]. */
    fun invoke(arguments: Map<String, String> = emptyMap()): FunctionResult = handler(arguments)
}

/**
 * Builder DSL for [KernelFunctionDefinition].
 *
 * @param name        Unique name within the plugin.
 * @param description Sent to the LLM as the tool description.
 * @param parameters  Ordered parameter descriptors.
 * @param handler     Invoked with argument values; must return [FunctionResult].
 */
fun kernelFunction(
    name: String,
    description: String = "",
    parameters: List<KernelParameterMetadata> = emptyList(),
    handler: (Map<String, String>) -> FunctionResult,
): KernelFunctionDefinition = KernelFunctionDefinition(
    metadata = KernelFunctionMetadata(
        pluginName = "",
        name = name,
        description = description,
        parameters = parameters,
    ),
    handler = handler,
)
