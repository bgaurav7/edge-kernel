package com.cortexswarm.cortexkernel.planning

/**
 * Output of [AutoFunctionCalling.execute].
 *
 * @param text           Final assistant response text after the tool-call loop completes.
 * @param modelId        Identifier of the model that produced the final response.
 * @param toolCallLog    Ordered log of every function invoked during the loop.
 * @param iterationCount Number of completion turns consumed (including the final text turn).
 */
data class AutoFunctionCallingResult(
    val text: String,
    val modelId: String? = null,
    val toolCallLog: List<ToolCallRecord> = emptyList(),
    val iterationCount: Int = 0,
)
