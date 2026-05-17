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

    /// Sets `executionSettings.toolChoice` to AUTO.
    public func withAutoToolChoice() -> AgentInvokeOptions {
        var options = self
        options.executionSettings.toolChoice = ToolChoice.auto
        return options
    }

    /// Sets `executionSettings.toolChoice` to NONE (disables tool calling).
    public func withNoToolChoice() -> AgentInvokeOptions {
        var options = self
        options.executionSettings.toolChoice = ToolChoice.none
        return options
    }

    /// Sets `executionSettings.toolChoice` to REQUIRED for a specific tool.
    public func withSpecificTool(_ name: String) -> AgentInvokeOptions {
        var options = self
        options.executionSettings.toolChoice = .tool(name)
        return options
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
