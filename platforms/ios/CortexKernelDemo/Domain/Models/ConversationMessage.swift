import Foundation

struct ConversationMessage: Identifiable, Sendable {
    let id: UUID
    let role: MessageRole
    let text: String
    var isError: Bool
    var isStreaming: Bool

    init(
        id: UUID = UUID(),
        role: MessageRole,
        text: String,
        isError: Bool = false,
        isStreaming: Bool = false
    ) {
        self.id = id
        self.role = role
        self.text = text
        self.isError = isError
        self.isStreaming = isStreaming
    }
}
