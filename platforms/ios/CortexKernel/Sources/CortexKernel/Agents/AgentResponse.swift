import Foundation

/// Result of a single ``ChatCompletionAgent/invoke(_:options:plugins:)`` call.
public struct AgentResponse: Sendable {
    public let text: String
    public let modelId: String?
    public let toolCallLog: [ToolCallRecord]

    /// Runtime diagnostics including token usage, timings, thinking content, and model metadata.
    /// Individual sub-fields are nil when the connector does not report them.
    public let diagnostics: AgentDiagnostics?

    public init(
        text: String,
        modelId: String? = nil,
        toolCallLog: [ToolCallRecord] = [],
        diagnostics: AgentDiagnostics? = nil
    ) {
        self.text = text
        self.modelId = modelId
        self.toolCallLog = toolCallLog
        self.diagnostics = diagnostics
    }
}
