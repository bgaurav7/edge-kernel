package com.cortexswarm.cortexkernel.plugins

/**
 * Marks a method as an invokable kernel function exposed to the LLM for tool calling.
 *
 * The function name defaults to the method name when left blank.
 * Parameter descriptions should be provided via [KernelFunctionParameter].
 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class KernelFunction(
    val name: String = "",
    val description: String = "",
)

/**
 * Provides LLM-facing metadata for a single parameter of a [KernelFunction].
 */
@Target(AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.RUNTIME)
annotation class KernelFunctionParameter(
    val description: String = "",
    val required: Boolean = true,
)
