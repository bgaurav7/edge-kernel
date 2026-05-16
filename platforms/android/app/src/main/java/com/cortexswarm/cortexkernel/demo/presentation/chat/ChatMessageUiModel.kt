package com.cortexswarm.cortexkernel.demo.presentation.chat

import com.cortexswarm.cortexkernel.demo.domain.models.ChatMessage
import com.cortexswarm.cortexkernel.demo.domain.models.MessageRole

data class ChatMessageUiModel(
    val id: String,
    val role: MessageRole,
    val text: String,
    val isError: Boolean,
    val isStreaming: Boolean,
)

fun ChatMessage.toUiModel() = ChatMessageUiModel(
    id = id,
    role = role,
    text = text,
    isError = isError,
    isStreaming = isStreaming,
)
