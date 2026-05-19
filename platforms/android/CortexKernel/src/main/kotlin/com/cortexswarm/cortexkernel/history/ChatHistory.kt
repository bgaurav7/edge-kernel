package com.cortexswarm.cortexkernel.history

import com.cortexswarm.cortexkernel.connectors.*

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

    fun addAssistantWithToolCallsMessage(toolCalls: List<ToolCall>, content: String? = null) {
        val meta = mapOf("__tool_calls" to encodeToolCalls(toolCalls))
        val parts = if (!content.isNullOrEmpty()) {
            listOf(ContentPart(ContentPartType.TEXT, emptyMap()).apply { text = content })
        } else {
            emptyList<ContentPart>()
        }
        _messages += ChatMessage(ChatRole.ASSISTANT, parts, emptyList(), meta)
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
            val args = call.arguments.entries.joinToString(",") { (k, v) ->
                """"${escapeJson(k)}":"${escapeJson(v)}""""
            }
            """{"id":"${escapeJson(call.id)}","name":"${escapeJson(call.name)}","arguments":{$args}}"""
        }

    private fun escapeJson(value: String): String =
        value.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
}
