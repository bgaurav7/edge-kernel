package com.cortexswarm.cortexkernel.planning

import com.cortexswarm.com.cortexswarm.cortexkernel.core.TokenUsage

/**
 * Output of [AutoFunctionCalling.execute].
 *
 * @param text            Final assistant response text after the tool-call loop completes.
 * @param modelId         Identifier of the model from diagnostics; null when not reported.
 * @param toolCallLog     Ordered log of every function invoked during the loop.
 * @param iterationCount  Number of completion turns consumed (including the final text turn).
 * @param usage           Aggregated Core [TokenUsage] across all iterations; null when not reported.
 * @param thinkingContent Chain-of-thought content from the final answer turn; null when absent.
 */
data class AutoFunctionCallingResult(
    val text: String,
    val modelId: String? = null,
    val toolCallLog: List<ToolCallRecord> = emptyList(),
    val iterationCount: Int = 0,
    val usage: TokenUsage? = null,
    val thinkingContent: String? = null,
)
