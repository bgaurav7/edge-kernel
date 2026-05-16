package com.cortexswarm.cortexkernel.history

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
 * @param role    Who authored this message.
 * @param content Text content of the message.
 * @param name    Optional display name (used by multi-agent scenarios).
 */
data class ChatMessage(
    val role: AuthorRole,
    val content: String,
    val name: String? = null,
)

/**
 * Ordered list of [ChatMessage]s representing the full conversation context.
 *
 * Used by [com.cortexswarm.cortexkernel.agents.ChatCompletionAgent] to build the
 * prompt payload and accumulate streaming responses.
 */
class ChatHistory {
    private val _messages = mutableListOf<ChatMessage>()
    val messages: List<ChatMessage> get() = _messages

    fun addSystemMessage(content: String) = add(AuthorRole.System, content)
    fun addUserMessage(content: String) = add(AuthorRole.User, content)
    fun addAssistantMessage(content: String) = add(AuthorRole.Assistant, content)

    private fun add(role: AuthorRole, content: String, name: String? = null) {
        _messages += ChatMessage(role, content, name)
    }
}
