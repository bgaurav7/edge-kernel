package com.cortexswarm.cortexkernel.demo.presentation.chat

import com.cortexswarm.cortexkernel.demo.domain.models.ChatMessage
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatRole

data class ChatMessageUiModel(
    val id: String,
    val role: ChatRole,
    val text: String,
    val isError: Boolean,
    val isStreaming: Boolean,
    val toolCalls: List<ToolCallUiModel> = emptyList(),
    val thinkingContent: String? = null,
    val imageData: ByteArray? = null,
)

fun ChatMessage.toUiModel(showThinking: Boolean) = ChatMessageUiModel(
    id = id,
    role = role,
    text = text,
    isError = isError,
    isStreaming = isStreaming,
    toolCalls = toolCalls.map { it.toUiModel() },
    thinkingContent = if (showThinking) thinkingContent else null,
    imageData = imageBytes,
)
