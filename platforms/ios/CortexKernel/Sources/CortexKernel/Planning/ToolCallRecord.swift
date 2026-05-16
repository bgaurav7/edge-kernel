import Foundation

/// Audit entry for one automatic function invocation.
public struct ToolCallRecord: Sendable {
    public let call: ToolCall
    public let result: String

    public init(call: ToolCall, result: String) {
        self.call = call
        self.result = result
    }
}
