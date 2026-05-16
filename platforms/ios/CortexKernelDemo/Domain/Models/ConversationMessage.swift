import Foundation

struct ConversationMessage: Identifiable, Sendable {
    let id: UUID
    let role: MessageRole
    let text: String
    var isError: Bool
    var isStreaming: Bool
    var toolCalls: [ToolCallTimelineEntry]
    var thinkingContent: String?

    init(
        id: UUID = UUID(),
        role: MessageRole,
        text: String,
        isError: Bool = false,
        isStreaming: Bool = false,
        toolCalls: [ToolCallTimelineEntry] = [],
        thinkingContent: String? = nil
    ) {
        self.id = id
        self.role = role
        self.text = text
        self.isError = isError
        self.isStreaming = isStreaming
        self.toolCalls = toolCalls
        self.thinkingContent = thinkingContent
    }
}
