package io.github.bgaurav7.litekernel.testing

import io.github.bgaurav7.litekernel.connectors.ChatMessage
import io.github.bgaurav7.litekernel.connectors.ExecutionSettings
import io.github.bgaurav7.litekernel.connectors.FinishReason
import io.github.bgaurav7.litekernel.connectors.InferenceResult
import io.github.bgaurav7.litekernel.connectors.ModelInfo
import io.github.bgaurav7.litekernel.connectors.StreamChunk
import io.github.bgaurav7.litekernel.connectors.StreamingListener
import io.github.bgaurav7.litekernel.connectors.ToolCallChunk

/**
 * Scripted connector that tracks how many blocking vs streaming calls were made.
 */
open class CountingScriptedChatConnector(
    private vararg val responses: InferenceResult,
) : StubChatCompletionConnector() {
    var completionCallCount = 0
    var streamingCallCount = 0

    override fun runCompletion(messages: List<ChatMessage>, settings: ExecutionSettings): InferenceResult {
        completionCallCount++
        return responses.first()
    }

    override fun runCompletionStreaming(
        messages: List<ChatMessage>,
        settings: ExecutionSettings,
        listener: StreamingListener,
    ) {
        val turnIndex = streamingCallCount++
        val result = responses[minOf(turnIndex, responses.size - 1)]
        var idx = 0
        if (result.text.isNotEmpty()) {
            listener.onChunk(StreamChunk(result.text, idx++, result.metadata))
        }
        result.toolCalls.forEachIndexed { i, call ->
            val chunk = StreamChunk("", idx++, emptyMap())
            chunk.toolCallChunk = ToolCallChunk(i, "{}").apply {
                id = call.id
                name = call.name
            }
            listener.onChunk(chunk)
        }
        val finish = StreamChunk("", idx, result.metadata)
        finish.finishReason = if (result.toolCalls.isEmpty()) FinishReason.STOP else FinishReason.TOOL_CALL
        listener.onChunk(finish)
        listener.onComplete(null)
    }

    override fun fetchModelInfo(): ModelInfo = ModelInfo("counting", emptyMap())

    override fun fetchModelId(): String = "counting"

    override fun fetchAttributes(): Map<String, String> = emptyMap()
}
