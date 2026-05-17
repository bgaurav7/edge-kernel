import CortexKernel
import CortexKernelCore
import Foundation

struct ChatUiState: Sendable {
    var messages: [ChatMessageUi] = []
    var isLoading = false
    var error: String?
    var canSend = true
    var isStreamingEnabled = true
    var canStop = false
}

enum ChatIntent: Sendable {
    case send(String)
    case sendImage(Data, String, String)
    case sendAudio(Data, String, String)
    case clear
    case stopGeneration
    case dismissError
}

struct ToolCallUi: Identifiable, Sendable {
    let id: String
    let pluginName: String
    let functionName: String
    let arguments: [String: String]
    let result: String
    let durationMs: Int64
    let success: Bool
}

struct ChatMessageUi: Identifiable, Sendable {
    let id: UUID
    let role: ChatRole
    let text: String
    let isError: Bool
    let isStreaming: Bool
    let toolCalls: [ToolCallUi]
    let thinkingContent: String?
    let imageData: Data?
}

extension ConversationMessage {
    func toUiModel(showThinking: Bool) -> ChatMessageUi {
        ChatMessageUi(
            id: id,
            role: role,
            text: text,
            isError: isError,
            isStreaming: isStreaming,
            toolCalls: toolCalls.map { record in
                ToolCallUi(
                    id: record.call.id,
                    pluginName: record.call.name.split(separator: ".").first.map(String.init) ?? "",
                    functionName: record.call.name.split(separator: ".").dropFirst().joined(separator: "."),
                    arguments: record.call.arguments,
                    result: record.result,
                    durationMs: 0,
                    success: !record.result.hasPrefix("Error:")
                )
            },
            thinkingContent: showThinking ? thinkingContent : nil,
            imageData: imageData
        )
    }
}
