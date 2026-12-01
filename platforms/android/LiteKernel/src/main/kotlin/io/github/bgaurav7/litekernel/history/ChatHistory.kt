package io.github.bgaurav7.litekernel.history

import io.github.bgaurav7.litekernel.connectors.*
import java.util.Base64

class ChatHistory {
    private val _messages = mutableListOf<ChatMessage>()
    val messages: List<ChatMessage> get() = _messages

    fun addSystemMessage(content: String) = addText(ChatRole.SYSTEM, content)
    fun addUserMessage(content: String) = addText(ChatRole.USER, content)
    fun addAssistantMessage(content: String) = addText(ChatRole.ASSISTANT, content)

    fun addUserImage(imageData: ByteArray, mimeType: String) {
        val part = ContentPart(ContentPartType.IMAGE).apply {
            data = Base64.getEncoder().encodeToString(imageData)
            this.mimeType = mimeType
        }
        _messages += ChatMessage(ChatRole.USER, listOf(part), emptyList(), emptyMap())
    }

    fun addUserAudio(audioData: ByteArray, mimeType: String = "audio/wav") {
        val part = ContentPart(ContentPartType.AUDIO).apply {
            data = Base64.getEncoder().encodeToString(audioData)
            this.mimeType = mimeType
        }
        _messages += ChatMessage(ChatRole.USER, listOf(part), emptyList(), emptyMap())
    }

    fun addAssistantWithToolCallsMessage(toolCalls: List<ToolCall>, content: String? = null) {
        val meta = mapOf(MetadataKeys.TOOL_CALLS to encodeToolCalls(toolCalls))
        val parts = if (!content.isNullOrEmpty()) {
            listOf(ContentPart(ContentPartType.TEXT).apply { text = content })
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
        val part = ContentPart(ContentPartType.TEXT).apply { this.text = text }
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
