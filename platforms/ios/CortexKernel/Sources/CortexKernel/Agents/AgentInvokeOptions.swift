import Foundation

/// Per-invocation options forwarded to the underlying connector and tool-call loop.
public struct AgentInvokeOptions: Sendable {
    public var executionSettings: ExecutionSettings
    public var maxToolIterations: Int

    public init(
        executionSettings: ExecutionSettings = ExecutionSettings(),
        maxToolIterations: Int = AutoFunctionCalling.defaultMaxIterations
    ) {
        self.executionSettings = executionSettings
        self.maxToolIterations = maxToolIterations
    }
}
