package com.cortexswarm.cortexkernel.demo.domain.models

import java.util.UUID

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val text: String,
    val isError: Boolean = false,
    val isStreaming: Boolean = false,
    val toolCalls: List<ToolCallTimelineEntry> = emptyList(),
    val thinkingContent: String? = null,
)
