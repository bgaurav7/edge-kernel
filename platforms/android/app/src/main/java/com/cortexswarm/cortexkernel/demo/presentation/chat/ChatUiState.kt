package com.cortexswarm.cortexkernel.demo.presentation.chat

data class ChatUiState(
    val messages: List<ChatMessageUiModel> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val canSend: Boolean = true,
    val isStreamingEnabled: Boolean = true,
    val canStop: Boolean = false,
)
