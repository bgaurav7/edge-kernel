package com.cortexswarm.cortexkernel.plugins

/**
 * Drives the automatic tool-call dispatch loop.
 *
 * When the model returns a tool-call response, [AutoFunctionCalling] resolves the
 * target function from [PluginRegistry], invokes it, injects the result back into
 * the conversation, and re-submits until the model produces a final text response
 * or the maximum iteration limit is reached.
 */
class AutoFunctionCalling(
    val maxIterations: Int = 10,
) {
    // TODO(MVP): invoke(toolCalls, registry) -> List<ToolResult>
    // TODO(MVP): guard against infinite loops with iteration counter
}
