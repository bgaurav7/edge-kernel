import CortexKernel
import CortexKernelCore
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
    let imageData: Data?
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
                    id: $0.call.id,
                    pluginName: "", 
                    functionName: $0.call.name,
                    arguments: $0.call.arguments,
                    result: $0.result,
                    durationMs: 0,
                    success: true 
                )
            },
            thinkingContent: showThinking ? thinkingContent : nil,
            imageData: imageData
        )
    }
}
