package com.cortexswarm.cortexkernel.agents

/**
 * Result of a single [ChatCompletionAgent.invoke] call.
 *
 * @param text    Concatenated text from all content blocks returned by the connector.
 * @param modelId Optional identifier of the model that produced the response.
 */
data class AgentResponse(
    val text: String,
    val modelId: String? = null,
)
