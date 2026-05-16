package com.cortexswarm.cortexkernel.agents

import com.cortexswarm.cortexkernel.diagnostics.AgentDiagnostics
import com.cortexswarm.cortexkernel.planning.ToolCallRecord

/**
 * Result of a single [ChatCompletionAgent.invoke] call.
 *
 * @param text         Final assistant response text.
 * @param modelId      Optional identifier of the model that produced the final response.
 * @param toolCallLog  Ordered log of every function invocation performed during the tool-call
 *                     loop. Empty when no plugins were triggered.
 * @param diagnostics  Runtime diagnostics including token usage, timings, thinking content, and
 *                     model metadata. Non-null for every invocation; individual sub-fields are
 *                     null when the connector does not report them.
 */
data class AgentResponse(
    val text: String,
    val modelId: String? = null,
    val toolCallLog: List<ToolCallRecord> = emptyList(),
    val diagnostics: AgentDiagnostics? = null,
)
