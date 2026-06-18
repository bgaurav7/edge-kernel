package com.cortexswarm.cortexkernel.testing

import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.ChatMessage
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.connectors.FinishReason
import com.cortexswarm.cortexkernel.connectors.InferenceResult
import com.cortexswarm.cortexkernel.connectors.ModelInfo
import com.cortexswarm.cortexkernel.connectors.StreamingListener
import com.cortexswarm.cortexkernel.connectors.ToolResult

/**
 * Open test double with no-op defaults for [ChatCompletionConnector] methods not under test.
 */
open class StubChatCompletionConnector : ChatCompletionConnector {
    override fun runCompletion(
        messages: List<ChatMessage>,
        settings: ExecutionSettings,
    ): InferenceResult = InferenceResult("", FinishReason.OTHER, emptyList(), emptyMap())

    override fun runCompletionStreaming(
        messages: List<ChatMessage>,
        settings: ExecutionSettings,
        listener: StreamingListener,
    ) {
        listener.onError("not implemented")
    }

    override fun submitToolResult(
        result: ToolResult,
        settings: ExecutionSettings,
    ): InferenceResult = InferenceResult("", FinishReason.OTHER, emptyList(), emptyMap())

    override fun fetchModelInfo(): ModelInfo = ModelInfo("stub", emptyMap())

    override fun fetchModelId(): String = "stub"

    override fun fetchAttributes(): Map<String, String> = emptyMap()

    override fun cancel() {}
}
