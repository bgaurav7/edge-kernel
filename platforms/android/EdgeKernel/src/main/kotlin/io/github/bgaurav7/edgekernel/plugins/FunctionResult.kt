package io.github.bgaurav7.edgekernel.plugins

/**
 * Outcome of a [KernelFunctionDefinition] invocation.
 *
 * Functions return a [Success] with a string value (suitable for injection back
 * into the LLM conversation) or an [Error] with a message. Using a sealed type
 * avoids throwing from handlers and keeps calling code explicit about failures.
 *
 * Use the factory helpers for concise construction:
 * ```kotlin
 * return FunctionResult.success("Sunny, 30°C")
 * return FunctionResult.failure("city parameter is required")
 * ```
 */
sealed class FunctionResult {

    /** Successful invocation; [value] is the string output of the function. */
    data class Success(val value: String) : FunctionResult() {
        override fun toString(): String = value
    }

    /** Failed invocation; [message] describes the cause. */
    data class Error(
        val message: String,
        val cause: Throwable? = null,
    ) : FunctionResult() {
        override fun toString(): String = "Error: $message"
    }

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

    companion object {
        /** Factory alias — equivalent to `FunctionResult.Success(value)`. */
        fun success(value: String): FunctionResult = Success(value)

        /**
         * Factory alias — equivalent to `FunctionResult.Error(message)`.
         *
         * Mirrors the Swift `.failure(message)` case so that cross-platform documentation
         * and team terminology can use `failure` uniformly.
         */
        fun failure(message: String, cause: Throwable? = null): FunctionResult =
            Error(message, cause)
    }
}
