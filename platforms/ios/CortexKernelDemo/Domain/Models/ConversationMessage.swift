import Foundation
import CortexKernel
import CortexKernelCore

struct ConversationMessage: Identifiable, Sendable {
    let id: UUID
    let role: ChatRole
    let text: String
    var isError: Bool
    var isStreaming: Bool
    var toolCalls: [ToolCallRecord]
    var thinkingContent: String?
    var imageData: Data?

    init(
        id: UUID = UUID(),
        role: ChatRole,
        text: String,
        isError: Bool = false,
        isStreaming: Bool = false,
        toolCalls: [ToolCallRecord] = [],
        thinkingContent: String? = nil,
        imageData: Data? = nil
    ) {
        self.id = id
        self.role = role
        self.text = text
        self.isError = isError
        self.isStreaming = isStreaming
        self.toolCalls = toolCalls
        self.thinkingContent = thinkingContent
        self.imageData = imageData
    }
}

extension ConversationMessage {
    func toCoreMessage() -> ChatMessage {
        ChatMessage(
            role: role,
            text: text,
            toolResults: [], // Results are handled via tool messages
            metadata: [:],
            thinkingContent: thinkingContent
        )
    }
}
