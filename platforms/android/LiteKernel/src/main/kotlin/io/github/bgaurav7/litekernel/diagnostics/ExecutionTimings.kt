package io.github.bgaurav7.litekernel.diagnostics

/**
 * Wall-clock timing measurements for an agent invocation.
 *
 * @param totalMs        Total elapsed milliseconds from [ChatCompletionAgent.invoke] entry to
 *                       return, including all tool-call iterations.
 * @param iterationCount Number of connector round-trips completed (tool iterations + final turn).
 */
data class ExecutionTimings(
    val totalMs: Long,
    val iterationCount: Int = 1,
)
