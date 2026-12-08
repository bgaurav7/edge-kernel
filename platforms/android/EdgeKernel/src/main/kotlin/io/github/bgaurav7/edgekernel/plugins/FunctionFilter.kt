package io.github.bgaurav7.edgekernel.plugins

import io.github.bgaurav7.edgekernel.connectors.ToolCall

/**
 * Intercepts a tool call before the model's requested function runs.
 *
 * A filter may approve (call [next]), block (return an [FunctionResult.Error]
 * without calling [next]), log, or rewrite the call. Calling [next] looks up
 * and runs the function named by the call it is given, with that call's
 * arguments — including the "Plugin or function not found" error for unknown
 * names. If a filter throws, the tool result is an error and the function does
 * not run (unless that filter already called [next]).
 *
 * The first registered filter is the outermost.
 */
fun interface FunctionFilter {
    fun invoke(call: ToolCall, next: (ToolCall) -> FunctionResult): FunctionResult
}
