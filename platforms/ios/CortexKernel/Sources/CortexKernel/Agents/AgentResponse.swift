@preconcurrency import CortexKernelCore
import Foundation

/// Result of a single `ChatCompletionAgent.invoke` call.
///
/// Wraps `CortexKernelCore.InferenceResult` and exposes convenience properties
/// (`text`, `modelId`) for backward compatibility.
public struct AgentResponse: @unchecked Sendable {
    /// The canonical inference result from the connector.
    public let result: InferenceResult

    /// Tool-call audit log for this invocation.
    public let toolCallLog: [ToolCallRecord]

    /// Runtime diagnostics including token usage, timings, thinking content, and model info.
    public let diagnostics: AgentDiagnostics?

    public init(
        result: InferenceResult,
        toolCallLog: [ToolCallRecord] = [],
        diagnostics: AgentDiagnostics? = nil
    ) {
        self.result = result
        self.toolCallLog = toolCallLog
        self.diagnostics = diagnostics
    }

    // MARK: - Convenience properties (backward compatible)

    /// The text content of the response.
    public var text: String { result.text }

    /// Model identifier from the cached `ModelInfo`; nil when unavailable.
    public var modelId: String? { diagnostics?.modelInfo?.modelId }
}
