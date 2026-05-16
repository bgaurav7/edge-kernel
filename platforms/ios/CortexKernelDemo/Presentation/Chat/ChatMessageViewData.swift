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
    let role: MessageRole
    let text: String
    let isError: Bool
    let isStreaming: Bool
    let toolCalls: [ToolCallViewData]
    let thinkingContent: String?
}

extension ConversationMessage {
    func toViewData(showThinking: Bool) -> ChatMessageViewData {
        ChatMessageViewData(
            id: id,
            role: role,
            text: text,
            isError: isError,
            isStreaming: isStreaming,
            toolCalls: toolCalls.map {
                ToolCallViewData(
                    id: $0.id,
                    pluginName: $0.pluginName,
                    functionName: $0.functionName,
                    arguments: $0.arguments,
                    result: $0.result,
                    durationMs: $0.durationMs,
                    success: $0.success
                )
            },
            thinkingContent: showThinking ? thinkingContent : nil
        )
    }
}
