package com.cortexswarm.cortexkernel.history

import com.cortexswarm.cortexkernel.connectors.*
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatCompletionConnector
import com.cortexswarm.com.cortexswarm.cortexkernel.core.EmbeddingConnector
import com.cortexswarm.com.cortexswarm.cortexkernel.core.StreamingListener
import java.util.UUID

class ChatHistory {
    private val _messages = mutableListOf<ChatMessage>()
    val messages: List<ChatMessage> get() = _messages

    fun addSystemMessage(content: String) = addText(ChatRole.SYSTEM, content)
    fun addUserMessage(content: String) = addText(ChatRole.USER, content)
    fun addAssistantMessage(content: String) = addText(ChatRole.ASSISTANT, content)

    fun addUserImage(imageData: ByteArray, mimeType: String, detail: ImageDetail = ImageDetail.AUTO) {
        val part = ContentPart(ContentPartType.IMAGE, emptyMap())
        part.imageBytes = imageData.toList()
        part.imageMimeType = mimeType
        part.imageDetail = detail
        _messages += ChatMessage(ChatRole.USER, listOf(part), emptyList(), emptyMap())
    }

    fun addUserAudio(audioData: ByteArray) {
        val part = ContentPart(ContentPartType.AUDIO, emptyMap())
        part.audioBytes = audioData.toList()
        _messages += ChatMessage(ChatRole.USER, listOf(part), emptyList(), emptyMap())
    }

    fun addAssistantWithToolCallsMessage(toolCalls: List<ToolCall>) {
        val meta = mapOf("__tool_calls" to encodeToolCalls(toolCalls))
        _messages += ChatMessage(ChatRole.ASSISTANT, emptyList(), emptyList(), meta)
    }

    fun addToolResultMessage(toolCallId: String, toolName: String, result: String, isError: Boolean = false) {
        val toolResult = ToolResult(toolCallId, toolName, result, isError)
        val msg = ChatMessage(ChatRole.TOOL, emptyList(), listOf(toolResult), emptyMap())
        msg.toolCallId = toolCallId
        _messages += msg
    }

    fun clear() = _messages.clear()

    private fun addText(role: ChatRole, text: String) {
        if (text.isEmpty()) return
        val part = ContentPart(ContentPartType.TEXT, emptyMap())
        part.text = text
        _messages += ChatMessage(role, listOf(part), emptyList(), emptyMap())
    }

    private fun encodeToolCalls(calls: List<ToolCall>): String =
        calls.joinToString(",", "[", "]") { call ->
            """{"id":"${call.id}","name":"${call.name}","arguments":{}}"""
        }
}
