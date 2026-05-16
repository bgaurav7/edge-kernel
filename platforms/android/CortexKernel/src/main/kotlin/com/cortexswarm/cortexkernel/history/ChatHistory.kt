package com.cortexswarm.cortexkernel.history

import com.cortexswarm.cortexkernel.connectors.ToolCall

/**
 * Role assigned to a [ChatMessage].
 */
enum class AuthorRole {
    System,
    User,
    Assistant,
    Tool,
}

/**
 * A single turn in the conversation.
 *
 * @param role        Who authored this message.
 * @param content     Text content (empty for assistant tool-call messages).
 * @param name        Optional display name (used in multi-agent scenarios).
 * @param toolCallId  Present on [AuthorRole.Tool] messages; links this result back to
 *                    the [ToolCall.id] that requested it.
 * @param toolCalls   Present on [AuthorRole.Assistant] messages that request function
 *                    invocations instead of producing a final text response.
 */
data class ChatMessage(
    val role: AuthorRole,
    val content: String,
    val name: String? = null,
    val toolCallId: String? = null,
    val toolCalls: List<ToolCall>? = null,
)

/**
 * Ordered list of [ChatMessage]s representing the full conversation context.
 *
 * Used by [com.cortexswarm.cortexkernel.agents.ChatCompletionAgent] and
 * [com.cortexswarm.cortexkernel.planning.AutoFunctionCalling] to build the prompt
 * payload and accumulate multi-turn history including tool results.
 */
class ChatHistory {
    private val _messages = mutableListOf<ChatMessage>()
    val messages: List<ChatMessage> get() = _messages

    fun addSystemMessage(content: String) = add(AuthorRole.System, content)
    fun addUserMessage(content: String) = add(AuthorRole.User, content)
    fun addAssistantMessage(content: String) = add(AuthorRole.Assistant, content)

    /**
     * Appends an assistant message that carries tool-call requests rather than text.
     *
     * Called by [com.cortexswarm.cortexkernel.planning.AutoFunctionCalling] when the
     * model returns [com.cortexswarm.cortexkernel.connectors.InferenceResult.toolCalls].
     */
    fun addAssistantWithToolCallsMessage(toolCalls: List<ToolCall>) {
        _messages += ChatMessage(
            role = AuthorRole.Assistant,
            content = "",
            toolCalls = toolCalls,
        )
    }

    /**
     * Appends a [AuthorRole.Tool] result message correlating to [toolCallId].
     *
     * @param toolCallId  The [ToolCall.id] this result answers.
     * @param result      String output of the invoked function.
     */
    fun addToolResultMessage(toolCallId: String, result: String) {
        _messages += ChatMessage(
            role = AuthorRole.Tool,
            content = result,
            toolCallId = toolCallId,
        )
    }

    /** Removes all messages. Safe to call on an already-empty history. */
    fun clear() {
        _messages.clear()
    }

    private fun add(role: AuthorRole, content: String, name: String? = null) {
        _messages += ChatMessage(role, content, name)
    }
}
