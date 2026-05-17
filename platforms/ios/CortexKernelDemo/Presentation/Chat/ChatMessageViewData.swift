import CortexKernel
import Foundation

struct ToolCallViewData: Identifiable, Sendable {
    let id: String
    let pluginName: String
    let functionName: String
    let arguments: [String: String]
    let result: String
    let durationMs: Int64
    let success: Bool
}

struct ChatMessageViewData: Identifiable, Sendable {
    let id: UUID
    let role: ChatRole
    let text: String
    let isError: Bool
    let isStreaming: Bool
    let toolCalls: [ToolCallViewData]
    let thinkingContent: String?
}

extension ChatMessage {
    func toViewData(showThinking: Bool) -> ChatMessageViewData {
        ChatMessageViewData(
            id: UUID(), // ChatMessage doesn't have ID, using transient UUID
            role: role,
            text: textContent,
            isError: false, 
            isStreaming: false,
            toolCalls: [], 
            thinkingContent: showThinking ? thinkingContent : nil
        )
    }
}
