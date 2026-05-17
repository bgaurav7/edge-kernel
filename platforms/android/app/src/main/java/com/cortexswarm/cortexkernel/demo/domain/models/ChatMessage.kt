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
    val imageBytes: ByteArray? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as ChatMessage
        if (id != other.id) return false
        return true
    }

    override fun hashCode(): Int = id.hashCode()
}
