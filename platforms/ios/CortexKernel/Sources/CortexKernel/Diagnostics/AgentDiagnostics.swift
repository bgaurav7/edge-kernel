import Foundation

/// Runtime diagnostics attached to every ``AgentResponse``.
///
/// All fields are optional — connectors that do not report a given signal leave the
/// corresponding field nil or empty, ensuring backward compatibility.
///
/// ```swift
/// let response = try await agent.invoke("What's the weather in Mumbai?")
/// print(response.diagnostics?.usage)
/// print(response.diagnostics?.toolCalls)
/// print(response.diagnostics?.thinking)
/// print(response.diagnostics?.timings)
/// print(response.diagnostics?.modelInfo)
/// ```
public struct AgentDiagnostics: Sendable {
    /// Aggregated token counts across all tool-call iterations.
    public let usage: TokenUsage?

    /// Ordered record of every function invoked during the tool-call loop.
    public let toolCalls: [ToolCallRecord]

    /// Reasoning / chain-of-thought text produced before the final answer; nil when absent.
    public let thinking: String?

    /// Wall-clock measurements for the invocation.
    public let timings: ExecutionTimings?

    /// Connector and model descriptor.
    public let modelInfo: ModelMetadata?

    public init(
        usage: TokenUsage? = nil,
        toolCalls: [ToolCallRecord] = [],
        thinking: String? = nil,
        timings: ExecutionTimings? = nil,
        modelInfo: ModelMetadata? = nil
    ) {
        self.usage = usage
        self.toolCalls = toolCalls
        self.thinking = thinking
        self.timings = timings
        self.modelInfo = modelInfo
    }
}
