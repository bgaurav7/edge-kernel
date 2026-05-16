/// Per-invocation options forwarded to the underlying connector.
public struct AgentInvokeOptions: Sendable {
    /// Inference parameters (temperature, max tokens, etc.).
    public var executionSettings: ExecutionSettings

    public init(executionSettings: ExecutionSettings = ExecutionSettings()) {
        self.executionSettings = executionSettings
    }
}
