package io.github.bgaurav7.edgekernel.plugins

/** Thrown when a [KernelFunctionDefinition] handler throws an unexpected exception. */
class FunctionInvocationException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
