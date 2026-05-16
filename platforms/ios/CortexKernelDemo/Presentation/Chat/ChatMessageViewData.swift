import Foundation

struct ChatMessageViewData: Identifiable, Sendable {
    let id: UUID
    let role: MessageRole
    let text: String
    let isError: Bool
}

extension ConversationMessage {
    func toViewData() -> ChatMessageViewData {
        ChatMessageViewData(id: id, role: role, text: text, isError: isError)
    }
}
