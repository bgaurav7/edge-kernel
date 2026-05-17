package com.cortexswarm.cortexkernel.demo.presentation.chat

import com.cortexswarm.cortexkernel.demo.domain.ChatMessage
import com.cortexswarm.cortexkernel.planning.ToolCallRecord
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatRole

data class ChatUiState(
    val messages: List<ChatMessageUi> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val canSend: Boolean = true,
    val isStreamingEnabled: Boolean = true,
    val canStop: Boolean = false,
)

sealed interface ChatIntent {
    data class Send(val text: String) : ChatIntent
    data class SendImage(val imageData: ByteArray, val mimeType: String, val prompt: String) : ChatIntent
    data class SendAudio(val audioData: ByteArray, val mimeType: String, val prompt: String) : ChatIntent
    data object Clear : ChatIntent
    data object StopGeneration : ChatIntent
    data object DismissError : ChatIntent
}

data class ToolCallUi(
    val id: String,
    val pluginName: String,
    val functionName: String,
    val arguments: Map<String, String>,
    val result: String,
    val durationMs: Long,
    val success: Boolean,
)

data class ChatMessageUi(
    val id: String,
    val role: ChatRole,
    val text: String,
    val isError: Boolean,
    val isStreaming: Boolean,
    val toolCalls: List<ToolCallUi> = emptyList(),
    val thinkingContent: String? = null,
    val imageData: ByteArray? = null,
)

fun ToolCallRecord.toUiModel() = ToolCallUi(
    id = call.id,
    pluginName = call.name.substringBefore('.', ""),
    functionName = call.name.substringAfter('.', call.name),
    arguments = call.arguments,
    result = result,
    durationMs = 0,
    success = !result.startsWith("Error:"),
)

fun ChatMessage.toUiModel(showThinking: Boolean) = ChatMessageUi(
    id = id,
    role = role,
    text = text,
    isError = isError,
    isStreaming = isStreaming,
    toolCalls = toolCalls.map { it.toUiModel() },
    thinkingContent = if (showThinking) thinkingContent else null,
    imageData = imageBytes,
)
