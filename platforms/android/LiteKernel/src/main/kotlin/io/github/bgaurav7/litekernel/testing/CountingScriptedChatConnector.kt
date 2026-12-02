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
    private var index = 0

    override fun runCompletion(messages: List<ChatMessage>, settings: ExecutionSettings): InferenceResult {
        completionCallCount++
        return nextResult() ?: InferenceResult("", FinishReason.STOP, emptyList(), emptyMap())
    }

    override fun runCompletionStreaming(
        messages: List<ChatMessage>,
        settings: ExecutionSettings,
        listener: StreamingListener,
    ) {
        streamingCallCount++
        val result = nextResult()
        if (result == null) {
            val final = StreamChunk("", 0, emptyMap())
            final.finishReason = FinishReason.STOP
            listener.onChunk(final)
            listener.onComplete(null)
            return
        }
        emitStreamingResult(result, listener)
    }

    private fun nextResult(): InferenceResult? {
        if (responses.isEmpty()) return null
        val result = responses[minOf(index, responses.size - 1)]
        index++
        return result
    }

    private fun emitStreamingResult(result: InferenceResult, listener: StreamingListener) {
        var idx = 0
        if (result.text.isNotEmpty()) {
            listener.onChunk(StreamChunk(result.text, idx++, result.metadata))
        }
        result.toolCalls.forEachIndexed { i, call ->
            val chunk = StreamChunk("", idx++, emptyMap())
            chunk.toolCallChunk = ToolCallChunk(i, toolCallArgumentsJson(call.arguments)).apply {
                id = call.id
                name = call.name
            }
            listener.onChunk(chunk)
        }
        val finish = StreamChunk("", idx, result.metadata)
        finish.finishReason = if (result.toolCalls.isEmpty()) result.finishReason else FinishReason.TOOL_CALL
        listener.onChunk(finish)
        listener.onComplete(result.usage)
    }

    override fun fetchModelInfo(): ModelInfo = ModelInfo("counting", emptyMap())

    override fun fetchModelId(): String = "counting"

    override fun fetchAttributes(): Map<String, String> = emptyMap()
}

private fun toolCallArgumentsJson(arguments: Map<String, String>): String {
    if (arguments.isEmpty()) return "{}"
    return arguments.entries.sortedBy { it.key }.joinToString(",", "{", "}") {
        "\"${escapeJsonString(it.key)}\":\"${escapeJsonString(it.value)}\""
    }
}

private fun escapeJsonString(value: String): String {
    val out = StringBuilder(value.length)
    for (ch in value) {
        when (ch) {
            '"' -> out.append("\\\"")
            '\\' -> out.append("\\\\")
            '\n' -> out.append("\\n")
            '\r' -> out.append("\\r")
            '\t' -> out.append("\\t")
            else -> if (ch < ' ') {
                out.append("\\u00")
                out.append(ch.code.toString(16).uppercase().padStart(2, '0'))
            } else {
                out.append(ch)
            }
        }
    }
    return out.toString()
}
