import Foundation

struct ToolCallTimelineEntry: Sendable, Identifiable {
    let id: String
    let pluginName: String
    let functionName: String
    let arguments: [String: String]
    let result: String
    let durationMs: Int64
    let success: Bool
}
