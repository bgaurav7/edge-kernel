@preconcurrency import CortexKernelCore
import Foundation

/// Audit entry for one automatic function invocation.
public struct ToolCallRecord: @unchecked Sendable {
    /// The tool-call request from `CortexKernelCore.InferenceResult.toolCalls`.
    public let call: ToolCall
    /// The string result returned by the plugin function.
    public let result: String

    public init(call: ToolCall, result: String) {
        self.call = call
        self.result = result
    }
}
