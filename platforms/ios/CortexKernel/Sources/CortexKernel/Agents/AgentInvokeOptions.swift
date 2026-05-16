@preconcurrency import CortexKernelCore
import Foundation

/// Per-invocation options forwarded to the underlying connector and tool-call loop.
public struct AgentInvokeOptions: @unchecked Sendable {
    public var executionSettings: ExecutionSettings
    public var maxToolIterations: Int

    public init(
        executionSettings: ExecutionSettings = defaultExecutionSettings(),
        maxToolIterations: Int = AutoFunctionCalling.defaultMaxIterations
    ) {
        self.executionSettings = executionSettings
        self.maxToolIterations = maxToolIterations
    }
}

/// Returns a `CortexKernelCore.ExecutionSettings` value with all-default values.
public func defaultExecutionSettings() -> ExecutionSettings {
    ExecutionSettings(
        temperature: 0.0,
        maxTokens: 0,
        topP: 1.0,
        stopSequences: [],
        candidateCount: 1,
        tools: []
    )
}
