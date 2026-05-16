package com.cortexswarm.cortexkernel.agents

import com.cortexswarm.cortexkernel.planning.ToolCallRecord

/**
 * Result of a single [ChatCompletionAgent.invoke] call.
 *
 * @param text         Final assistant response text.
 * @param modelId      Optional identifier of the model that produced the final response.
 * @param toolCallLog  Ordered log of every function invocation performed during the tool-call
 *                     loop. Empty when no plugins were triggered.
 */
data class AgentResponse(
    val text: String,
    val modelId: String? = null,
    val toolCallLog: List<ToolCallRecord> = emptyList(),
)
