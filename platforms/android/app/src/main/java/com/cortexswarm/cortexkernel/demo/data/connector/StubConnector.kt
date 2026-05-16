package com.cortexswarm.cortexkernel.demo.data.connector

import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.connectors.InferenceResult
import com.cortexswarm.cortexkernel.connectors.StreamingChunk
import com.cortexswarm.cortexkernel.connectors.ToolCall
import com.cortexswarm.cortexkernel.history.AuthorRole
import com.cortexswarm.cortexkernel.history.ChatMessage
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
        "CortexKernel Phase 6 is streaming! Chunks arrive token-by-token as the model generates them.",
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
            return InferenceResult(
                toolCalls = listOf(
                    ToolCall(
                        id = "tc-${System.nanoTime()}",
                        name = "Echo.echo",
                        arguments = mapOf("text" to lastUser.ifBlank { "hello" }),
                    ),
                ),
                modelId = MODEL_ID,
            )
        }

        return InferenceResult(
            text = buildPlainReply(lastUser, messages),
            modelId = MODEL_ID,
        )
    }

    override fun runCompletionStreaming(
        messages: List<ChatMessage>,
        settings: ExecutionSettings,
    ): Flow<StreamingChunk> = flow {
        if (shouldRequestTool(messages, settings)) {
            emit(StreamingChunk(textDelta = "", isFinal = true, modelId = MODEL_ID))
            return@flow
        }
        val reply = buildPlainReply(latestUserText(messages), messages)
        val words = reply.split(" ")
        words.forEachIndexed { i, word ->
            val delta = if (i == 0) word else " $word"
            emit(StreamingChunk(textDelta = delta))
            delay(WORD_DELAY_MS)
        }
        emit(StreamingChunk(textDelta = "", isFinal = true, modelId = MODEL_ID))
    }

    private fun buildPlainReply(userText: String, messages: List<ChatMessage>): String {
        val toolEcho = messages.lastOrNull { it.role == AuthorRole.Tool }?.content
        if (toolEcho != null) {
            val prefix =
                "[[thinking]]Model requested Echo.echo; composing final answer from tool output.[[/thinking]] "
            return "${prefix}Tool result applied. Echo returned: \"$toolEcho\""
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
        val lastUserIdx = messages.indexOfLast { it.role == AuthorRole.User }
        if (lastUserIdx < 0) return false
        val afterUser = messages.drop(lastUserIdx + 1)
        if (afterUser.any { it.role == AuthorRole.Tool }) return false
        val userText = messages[lastUserIdx].content.lowercase()
        return userText.contains("tool") || userText.contains("echo") || userText.contains("invoke")
    }

    private fun latestUserText(messages: List<ChatMessage>): String =
        messages.lastOrNull { it.role == AuthorRole.User }?.content.orEmpty()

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
