package io.github.bgaurav7.edgekernel.testing

import io.github.bgaurav7.edgekernel.connectors.ChatCompletionConnector
import io.github.bgaurav7.edgekernel.connectors.ChatMessage
import io.github.bgaurav7.edgekernel.connectors.ExecutionSettings
import io.github.bgaurav7.edgekernel.connectors.FinishReason
import io.github.bgaurav7.edgekernel.connectors.InferenceResult
import io.github.bgaurav7.edgekernel.connectors.ModelInfo
import io.github.bgaurav7.edgekernel.connectors.StreamingListener
import io.github.bgaurav7.edgekernel.connectors.ToolResult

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
