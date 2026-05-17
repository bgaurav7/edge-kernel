package com.cortexswarm.cortexkernel.history

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatMessage
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatRole
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ContentPart
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ContentPartType
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ImageDetail
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolCall
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolResult


/**
 * Ordered list of [ChatMessage]s representing the full conversation context.
 *
 * Stores canonical Core [ChatMessage] objects internally. All helper methods construct
 * Core types, encapsulating the multimodal [ContentPart] structure from callers who
 * only need text-based conversations.
 *
 * Used by [com.cortexswarm.cortexkernel.agents.ChatCompletionAgent] and
 * [com.cortexswarm.cortexkernel.planning.AutoFunctionCalling] to build the prompt
 * payload and accumulate multi-turn history including tool results.
 */
class ChatHistory {
    private val _messages = mutableListOf<ChatMessage>()
    val messages: List<ChatMessage> get() = _messages

    fun addSystemMessage(content: String) = addText(ChatRole.SYSTEM, content)
    fun addUserMessage(content: String) = addText(ChatRole.USER, content)
    fun addAssistantMessage(content: String) = addText(ChatRole.ASSISTANT, content)

    /** Adds a user message with an image from raw bytes. */
    fun addUserImage(
        imageData: ByteArray,
        mimeType: String,
        detail: ImageDetail = ImageDetail.AUTO,
    ) {
        val part = ContentPart(ContentPartType.IMAGE, emptyMap())
        part.imageBytes = imageData.toList()
        part.imageMimeType = mimeType
        part.imageDetail = detail
        _messages += ChatMessage(ChatRole.USER, listOf(part), emptyList(), emptyMap())
    }

    /** Adds a user message with an image from a URL or file path. */
    fun addUserImage(imageUrl: String) {
        val part = ContentPart(ContentPartType.IMAGE, emptyMap())
        part.imageUrl = imageUrl
        _messages += ChatMessage(ChatRole.USER, listOf(part), emptyList(), emptyMap())
    }

    /** Adds a user message with audio from raw bytes (WAV). */
    fun addUserAudio(audioData: ByteArray) {
        val part = ContentPart(ContentPartType.AUDIO, emptyMap())
        part.audioBytes = audioData.toList()
        _messages += ChatMessage(ChatRole.USER, listOf(part), emptyList(), emptyMap())
    }

    /** Adds a user message with audio from a URL or file path (WAV). */
    fun addUserAudio(audioUrl: String) {
        val part = ContentPart(ContentPartType.AUDIO, emptyMap())
        part.audioUrl = audioUrl
        _messages += ChatMessage(ChatRole.USER, listOf(part), emptyList(), emptyMap())
    }

    /** Appends a message with multiple content parts. */
    fun addMessage(role: ChatRole, parts: List<ContentPart>) {
        _messages += ChatMessage(role, parts, emptyList(), emptyMap())
    }

    /**
     * Appends an assistant message that carries tool-call requests rather than final text.
     *
     * Tool call intent is encoded in [ChatMessage.metadata] under the
     * `"__tool_calls"` key as a compact JSON array so downstream connectors can reconstruct
     * the full multi-turn context when building native prompt payloads.
     *
     * Called by [com.cortexswarm.cortexkernel.planning.AutoFunctionCalling] when the
     * model returns [com.cortexswarm.com.cortexswarm.cortexkernel.core.InferenceResult.toolCalls].
     */
    fun addAssistantWithToolCallsMessage(toolCalls: List<ToolCall>) {
        val emptyTextPart = textPart("")
        val meta = mapOf(META_TOOL_CALLS to encodeToolCalls(toolCalls))
        val msg = ChatMessage(ChatRole.ASSISTANT, listOf(emptyTextPart), emptyList(), meta)
        _messages += msg
    }

    /**
     * Appends a [ChatRole.TOOL] result message correlating to [toolCallId].
     *
     * @param toolCallId  The [ToolCall.id] this result answers.
     * @param toolName    The [ToolCall.name] that was invoked.
     * @param result      String output of the invoked function.
     * @param isError     True when the function invocation failed.
     */
    fun addToolResultMessage(
        toolCallId: String,
        toolName: String,
        result: String,
        isError: Boolean = false,
    ) {
        val toolResult = ToolResult(toolCallId, toolName, result, isError)
        val emptyTextPart = textPart("")
        val msg = ChatMessage(ChatRole.TOOL, listOf(emptyTextPart), listOf(toolResult), emptyMap())
        msg.toolCallId = toolCallId
        _messages += msg
    }

    /** Removes all messages. Safe to call on an already-empty history. */
    fun clear() {
        _messages.clear()
    }

    // ── Private helpers ───────────────────────────────────────────────────

    private fun addText(role: ChatRole, content: String, name: String? = null) {
        val msg = ChatMessage(role, listOf(textPart(content)), emptyList(), emptyMap())
        msg.name = name
        _messages += msg
    }

    private fun textPart(text: String): ContentPart {
        val part = ContentPart(ContentPartType.TEXT, emptyMap())
        part.text = text
        return part
    }

    companion object {
        /**
         * Metadata key used to store serialised tool-call requests on assistant messages.
         * Connectors that support multi-turn tool calling read this key to reconstruct
         * the assistant's tool-call intent when building native prompt payloads.
         */
        const val META_TOOL_CALLS = "__tool_calls"
    }
}

// ── Tool-call JSON encoding ───────────────────────────────────────────────────

/**
 * Serialises a list of [ToolCall]s to a compact JSON array without external dependencies.
 * Only string escaping is required since arguments are `Map<String, String>`.
 */
internal fun encodeToolCalls(toolCalls: List<ToolCall>): String =
    toolCalls.joinToString(",", "[", "]") { call ->
        val argsJson = call.arguments.entries.joinToString(",", "{", "}") { (k, v) ->
            "\"${k.jsonEscape()}\":\"${v.jsonEscape()}\""
        }
        "{\"id\":\"${call.id.jsonEscape()}\",\"name\":\"${call.name.jsonEscape()}\",\"arguments\":$argsJson}"
    }

private fun String.jsonEscape(): String = replace("\\", "\\\\")
    .replace("\"", "\\\"")
    .replace("\n", "\\n")
    .replace("\r", "\\r")
    .replace("\t", "\\t")
