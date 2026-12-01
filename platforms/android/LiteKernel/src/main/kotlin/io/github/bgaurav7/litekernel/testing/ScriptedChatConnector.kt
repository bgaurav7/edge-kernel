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
 * Returns each scripted [InferenceResult] in order for blocking and streaming completion.
 */
open class ScriptedChatConnector(
    private vararg val responses: InferenceResult,
) : StubChatCompletionConnector() {
    private var index = 0
    val capturedSettings = mutableListOf<ExecutionSettings>()
    var callCount = 0

    override fun runCompletion(messages: List<ChatMessage>, settings: ExecutionSettings): InferenceResult {
        capturedSettings.add(settings)
        callCount++
        return responses[index++]
    }

    override fun runCompletionStreaming(
        messages: List<ChatMessage>,
        settings: ExecutionSettings,
        listener: StreamingListener,
    ) {
        capturedSettings.add(settings)
        val result = responses[minOf(index, responses.size - 1)]
        index++
        callCount++
        emitStreamingResult(result, listener)
    }

    override fun fetchModelInfo(): ModelInfo = ModelInfo("scripted", emptyMap())

    override fun fetchModelId(): String = "scripted"

    override fun fetchAttributes(): Map<String, String> = emptyMap()

    protected fun emitStreamingResult(result: InferenceResult, listener: StreamingListener) {
        var chunkIndex = 0
        if (result.text.isNotEmpty()) {
            listener.onChunk(StreamChunk(result.text, chunkIndex++, result.metadata))
        }
        result.toolCalls.forEachIndexed { i, call ->
            val chunk = StreamChunk("", chunkIndex++, emptyMap())
            chunk.toolCallChunk = ToolCallChunk(
                i,
                if (call.arguments.isEmpty()) {
                    "{}"
                } else {
                    call.arguments.entries.joinToString(",", "{", "}") {
                        "\"${it.key}\":\"${it.value}\""
                    }
                },
            ).apply {
                id = call.id
                name = call.name
            }
            listener.onChunk(chunk)
        }
        val finish = StreamChunk("", chunkIndex, result.metadata)
        finish.finishReason = if (result.toolCalls.isEmpty()) result.finishReason else FinishReason.TOOL_CALL
        listener.onChunk(finish)
        listener.onComplete(null)
    }
}
