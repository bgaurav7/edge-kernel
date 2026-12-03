package io.github.bgaurav7.edgekernel.testing

import io.github.bgaurav7.edgekernel.connectors.ChatMessage
import io.github.bgaurav7.edgekernel.connectors.ExecutionSettings
import io.github.bgaurav7.edgekernel.connectors.FinishReason
import io.github.bgaurav7.edgekernel.connectors.InferenceResult
import io.github.bgaurav7.edgekernel.connectors.ModelInfo
import io.github.bgaurav7.edgekernel.connectors.StreamChunk
import io.github.bgaurav7.edgekernel.connectors.StreamingListener
import io.github.bgaurav7.edgekernel.connectors.ToolCallChunk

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
        return nextResult() ?: InferenceResult("", FinishReason.STOP, emptyList(), emptyMap())
    }

    override fun runCompletionStreaming(
        messages: List<ChatMessage>,
        settings: ExecutionSettings,
        listener: StreamingListener,
    ) {
        capturedSettings.add(settings)
        callCount++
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
                toolCallArgumentsJson(call.arguments),
            ).apply {
                id = call.id
                name = call.name
            }
            listener.onChunk(chunk)
        }
        val finish = StreamChunk("", chunkIndex, result.metadata)
        finish.finishReason = if (result.toolCalls.isEmpty()) result.finishReason else FinishReason.TOOL_CALL
        listener.onChunk(finish)
        listener.onComplete(result.usage)
    }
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
