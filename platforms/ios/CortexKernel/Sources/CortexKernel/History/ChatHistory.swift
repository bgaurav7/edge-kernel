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
    public let name: String?
    public let toolCallId: String?
    public let toolCalls: [ToolCall]?

    public init(
        role: AuthorRole,
        content: String,
        name: String? = nil,
        toolCallId: String? = nil,
        toolCalls: [ToolCall]? = nil
    ) {
        self.role = role
        self.content = content
        self.name = name
        self.toolCallId = toolCallId
        self.toolCalls = toolCalls
    }
}

/// Ordered list of ``ChatMessage``s representing the full conversation context.
public final class ChatHistory: @unchecked Sendable {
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

    public func addAssistantWithToolCallsMessage(_ toolCalls: [ToolCall]) {
        _messages.append(ChatMessage(role: .assistant, content: "", toolCalls: toolCalls))
    }

    public func addToolResultMessage(toolCallId: String, result: String) {
        _messages.append(ChatMessage(role: .tool, content: result, toolCallId: toolCallId))
    }

    /// Removes all messages. Safe to call on an already-empty history.
    public func clear() {
        _messages.removeAll()
    }

    private func add(role: AuthorRole, content: String, name: String? = nil) {
        _messages.append(ChatMessage(role: role, content: content, name: name))
    }
}
