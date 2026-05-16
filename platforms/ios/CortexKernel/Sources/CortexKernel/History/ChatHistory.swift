import Foundation

/// Role assigned to a ``ChatMessage``.
public enum AuthorRole: String, Sendable {
    case system
    case user
    case assistant
    case tool
}

/// A single turn in the conversation.
public struct ChatMessage: Sendable {
    public let role: AuthorRole
    public let content: String
    /// Optional display name (used in multi-agent scenarios).
    public let name: String?

    public init(role: AuthorRole, content: String, name: String? = nil) {
        self.role = role
        self.content = content
        self.name = name
    }
}

/// Ordered list of ``ChatMessage``s representing the full conversation context.
///
/// Used by ``ChatCompletionAgent`` to build the prompt payload and accumulate
/// streaming responses.
public final class ChatHistory {
    private var _messages: [ChatMessage] = []
    public var messages: [ChatMessage] { _messages }

    public init() {}

    public func addSystemMessage(_ content: String) {
        add(role: .system, content: content)
    }

    public func addUserMessage(_ content: String) {
        add(role: .user, content: content)
    }

    public func addAssistantMessage(_ content: String) {
        add(role: .assistant, content: content)
    }

    private func add(role: AuthorRole, content: String, name: String? = nil) {
        _messages.append(ChatMessage(role: role, content: content, name: name))
    }
}
