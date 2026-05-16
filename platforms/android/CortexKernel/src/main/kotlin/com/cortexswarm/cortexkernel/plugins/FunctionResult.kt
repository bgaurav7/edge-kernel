package com.cortexswarm.cortexkernel.plugins

/**
 * Outcome of a [KernelFunctionDefinition] invocation.
 *
 * Functions return a [Success] with a string value (suitable for injection back
 * into the LLM conversation) or an [Error] with a message. Using a sealed type
 * avoids throwing from handlers and keeps calling code explicit about failures.
 */
sealed class FunctionResult {

    /** Successful invocation; [value] is the string output of the function. */
    data class Success(val value: String) : FunctionResult()

    /** Failed invocation; [message] describes the cause. */
    data class Error(
        val message: String,
        val cause: Throwable? = null,
    ) : FunctionResult()

    val isSuccess: Boolean get() = this is Success

    /** Returns the value or `null` if this is an [Error]. */
    fun getOrNull(): String? = (this as? Success)?.value

    /**
     * Returns the value or throws [FunctionInvocationException] if this is an [Error].
     */
    fun getOrThrow(): String = when (this) {
        is Success -> value
        is Error -> throw FunctionInvocationException(message, cause = cause)
    }

    override fun toString(): String = when (this) {
        is Success -> value
        is Error -> "Error: $message"
    }
}
