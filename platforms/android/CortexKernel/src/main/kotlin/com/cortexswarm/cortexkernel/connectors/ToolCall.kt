package com.cortexswarm.cortexkernel.connectors

/**
 * A structured function-call request emitted by the model during a completion turn.
 *
 * @param id        Unique identifier assigned to this call (used to correlate tool results).
 * @param name      Fully-qualified function name in the form `PluginName.functionName`.
 * @param arguments Key-value map of argument names to string values provided by the model.
 */
data class ToolCall(
    val id: String,
    val name: String,
    val arguments: Map<String, String>,
)
