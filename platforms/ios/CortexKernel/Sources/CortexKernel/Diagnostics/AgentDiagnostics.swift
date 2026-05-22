@preconcurrency import CortexKernelCore
import Foundation

/// Runtime diagnostics attached to every `AgentResponse`.
///
/// - `usage` uses `CortexKernelCore.TokenUsage` (all counts are `Int32`).
/// - `modelInfo` uses `CortexKernelCore.ModelInfo` (`modelId`, `displayName`, `attributes`).
///
/// All fields are optional — connectors that do not report a given signal leave the
/// corresponding field nil, ensuring backward compatibility.
public struct AgentDiagnostics: @unchecked Sendable {
    /// Aggregated token counts across all tool-call iterations.
    public let usage: TokenUsage?

    /// Ordered record of every function invoked during the tool-call loop.
    public let toolCalls: [ToolCallRecord]

    /// Chain-of-thought text from `InferenceResult.metadata[MetadataKeys.thinking]`; nil when absent.
    public let thinking: String?

    /// Wall-clock measurements for the invocation.
    public let timings: ExecutionTimings?

    /// Model descriptor from `ChatCompletionConnector.fetchModelInfo()`.
    public let modelInfo: ModelInfo?

    public init(
        usage: TokenUsage? = nil,
        toolCalls: [ToolCallRecord] = [],
        thinking: String? = nil,
        timings: ExecutionTimings? = nil,
        modelInfo: ModelInfo? = nil
    ) {
        self.usage = usage
        self.toolCalls = toolCalls
        self.thinking = thinking
        self.timings = timings
        self.modelInfo = modelInfo
    }
}
