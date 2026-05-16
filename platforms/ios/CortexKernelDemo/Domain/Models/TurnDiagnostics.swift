import Foundation

struct TurnDiagnostics: Sendable {
    let promptTokens: Int
    let completionTokens: Int
    let totalTokens: Int
    let thinkingContent: String?
    let executionMs: Int64
    let toolCalls: [ToolCallTimelineEntry]
    let modelId: String?
}
