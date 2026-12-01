package io.github.bgaurav7.litekernel.agents

import io.github.bgaurav7.litekernel.connectors.InferenceResult
import io.github.bgaurav7.litekernel.diagnostics.AgentDiagnostics
import io.github.bgaurav7.litekernel.planning.ToolCallRecord

/**
 * Result of a single [ChatCompletionAgent.invoke] call.
 *
 * Wraps the canonical Core [InferenceResult] while adding orchestration-layer
 * context: the tool-call audit log and agent diagnostics.
 *
 * @param result       Core inference result containing the final text response.
 * @param toolCallLog  Ordered log of every function invocation performed during the
 *                     tool-call loop. Empty when no plugins were triggered.
 * @param diagnostics  Runtime diagnostics including token usage, timings, thinking content,
 *                     and model metadata. Individual sub-fields are null when the connector
 *                     does not report them.
 */
data class AgentResponse(
    val result: InferenceResult,
    val toolCallLog: List<ToolCallRecord> = emptyList(),
    val diagnostics: AgentDiagnostics? = null,
) {
    /** Final assistant response text, sourced from [InferenceResult.text]. */
    val text: String get() = result.text

    /** Model identifier from diagnostics. Null when the connector does not report it. */
    val modelId: String? get() = diagnostics?.modelInfo?.modelId
}
