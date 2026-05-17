import CortexKernelCore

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
                    pluginName: "", // We might need to resolve this if available
                    functionName: $0.call.name,
                    arguments: $0.call.arguments,
                    result: $0.result,
                    durationMs: 0, // Duration not available in record
                    success: true // Success not available in record
                )
            },
            thinkingContent: showThinking ? thinkingContent : nil
        )
    }
}
