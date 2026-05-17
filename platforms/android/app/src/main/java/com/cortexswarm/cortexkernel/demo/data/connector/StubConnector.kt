package com.cortexswarm.cortexkernel.demo.data.connector

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatMessage
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatRole
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ExecutionSettings
import com.cortexswarm.com.cortexswarm.cortexkernel.core.FinishReason
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ModelInfo
import com.cortexswarm.com.cortexswarm.cortexkernel.core.StreamChunk
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolCall
import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.InferenceResult
import com.cortexswarm.cortexkernel.connectors.makeInferenceResult
import com.cortexswarm.cortexkernel.connectors.isFinal
import com.cortexswarm.cortexkernel.connectors.textContent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Simulated connector for demo builds.
 *
 * Triggers automatic tool calls when the user message contains "tool" or "echo".
 * Includes optional thinking blocks when the message contains "thinking".
 */
class StubConnector : ChatCompletionConnector {

    private val replies = listOf(
        "Hello! I'm a stub connector. Connect a real LiteRT-LM model to enable on-device AI.",
        "CortexKernel Phase 1 is complete! Core types are now the canonical AI contract layer.",
        "Multi-turn history is active — I remember our previous messages within this session.",
        "This is a simulated streaming response. Plug in a real connector for live inference.",
        "The kernel, service registry, agent, and streaming layer are all wired up correctly.",
    )
    private var index = 0

    override fun runCompletion(
        messages: List<ChatMessage>,
        settings: ExecutionSettings,
    ): InferenceResult {
        Thread.sleep(700)
        val lastUser = latestUserText(messages)

        if (shouldRequestTool(messages, settings)) {
            return makeInferenceResult(
                text = "",
                finishReason = FinishReason.TOOL_CALL,
                toolCalls = listOf(
                    ToolCall(
                        id = "tc-${System.nanoTime()}",
                        name = "Echo.echo",
                        arguments = mapOf("text" to lastUser.ifBlank { "hello" }),
                    ),
                ),
            )
        }

        return makeInferenceResult(text = buildPlainReply(lastUser, messages))
    }

    override fun runCompletionStreaming(
        messages: List<ChatMessage>,
        settings: ExecutionSettings,
    ): Flow<StreamChunk> = flow {
        if (shouldRequestTool(messages, settings)) {
            val finalChunk = StreamChunk("", 0, emptyMap())
            finalChunk.finishReason = FinishReason.TOOL_CALL
            emit(finalChunk)
            return@flow
        }
        val reply = buildPlainReply(latestUserText(messages), messages)
        val words = reply.split(" ")
        var chunkIndex = 0
        words.forEachIndexed { i, word ->
            val delta = if (i == 0) word else " $word"
            emit(StreamChunk(delta, chunkIndex++, emptyMap()))
            delay(WORD_DELAY_MS)
        }
        val finalChunk = StreamChunk("", chunkIndex, emptyMap())
        finalChunk.finishReason = FinishReason.STOP
        emit(finalChunk)
    }

    override fun fetchModelInfo(): ModelInfo = ModelInfo(
        modelId = MODEL_ID,
        attributes = mapOf(
            "display_name" to MODEL_NAME,
            "connector" to CONNECTOR_NAME,
            "family" to MODEL_FAMILY,
            "backend" to BACKEND,
            "context_length" to CONTEXT_WINDOW.toString(),
        ),
    )

    private fun buildPlainReply(userText: String, messages: List<ChatMessage>): String {
        val toolResult = messages.lastOrNull { it.role == ChatRole.TOOL }
            ?.toolResults?.firstOrNull()?.result
        if (toolResult != null) {
            val prefix =
                "[[thinking]]Model requested Echo.echo; composing final answer from tool output.[[/thinking]] "
            return "${prefix}Tool result applied. Echo returned: \"$toolResult\""
        }
        val base = if (userText.contains("thinking", ignoreCase = true)) {
            "[[thinking]]The user asked for reasoning visibility. Summarizing the stub reply.[[/thinking]] "
        } else {
            ""
        }
        return base + replies[index++ % replies.size]
    }

    private fun shouldRequestTool(messages: List<ChatMessage>, settings: ExecutionSettings): Boolean {
        if (settings.tools.isEmpty()) return false
        val lastUserIdx = messages.indexOfLast { it.role == ChatRole.USER }
        if (lastUserIdx < 0) return false
        val afterUser = messages.drop(lastUserIdx + 1)
        if (afterUser.any { it.role == ChatRole.TOOL }) return false
        val userText = messages[lastUserIdx].textContent.lowercase()
        return userText.contains("tool") || userText.contains("echo") || userText.contains("invoke")
    }

    private fun latestUserText(messages: List<ChatMessage>): String =
        messages.lastOrNull { it.role == ChatRole.USER }?.textContent.orEmpty()

    companion object {
        const val MODEL_ID = "stub-v1"
        const val CONNECTOR_NAME = "StubConnector (demo)"
        const val MODEL_NAME = "CortexKernel Stub"
        const val MODEL_FAMILY = "stub-sim"
        const val BACKEND = "on-device-simulated"
        const val CONTEXT_WINDOW = 8192
        private const val WORD_DELAY_MS = 60L
    }
}
