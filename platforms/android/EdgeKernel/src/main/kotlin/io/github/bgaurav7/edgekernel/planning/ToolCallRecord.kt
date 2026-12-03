package io.github.bgaurav7.edgekernel.planning

import io.github.bgaurav7.edgekernel.connectors.ToolCall

/**
 * Audit entry for a single function invocation performed during an automatic tool-call loop.
 *
 * Collected by [AutoFunctionCalling] and surfaced through
 * [io.github.bgaurav7.edgekernel.agents.AgentResponse.toolCallLog] for diagnostics and UI display.
 *
 * Uses the canonical Core [ToolCall] type for the invocation request.
 *
 * @param call   The [ToolCall] the model requested.
 * @param result String output of the invoked function (may represent an error).
 */
data class ToolCallRecord(
    val call: ToolCall,
    val result: String,
)
