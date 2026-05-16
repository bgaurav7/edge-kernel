import Foundation

/// Result of a single ``ChatCompletionAgent/invoke(_:options:plugins:)`` call.
public struct AgentResponse: Sendable {
    public let text: String
    public let modelId: String?
    public let toolCallLog: [ToolCallRecord]

    public init(text: String, modelId: String? = nil, toolCallLog: [ToolCallRecord] = []) {
        self.text = text
        self.modelId = modelId
        self.toolCallLog = toolCallLog
    }
}
