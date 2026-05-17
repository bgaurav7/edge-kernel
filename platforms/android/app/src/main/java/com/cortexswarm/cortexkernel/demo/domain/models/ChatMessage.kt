package com.cortexswarm.cortexkernel.demo.domain.models

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatRole
import com.cortexswarm.cortexkernel.planning.ToolCallRecord
import java.util.UUID

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: ChatRole,
    val text: String,
    val isError: Boolean = false,
    val isStreaming: Boolean = false,
    val toolCalls: List<ToolCallRecord> = emptyList(),
    val thinkingContent: String? = null,
)
