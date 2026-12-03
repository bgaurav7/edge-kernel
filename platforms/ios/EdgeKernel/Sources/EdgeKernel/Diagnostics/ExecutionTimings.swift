import Foundation

/// Wall-clock timing measurements for an agent invocation.
public struct ExecutionTimings: Sendable {
    /// Total elapsed milliseconds from ``ChatCompletionAgent/invoke(_:options:plugins:)`` entry
    /// to return, including all tool-call iterations.
    public let totalMs: Int64

    /// Number of connector round-trips completed (tool iterations + final answer turn).
    public let iterationCount: Int

    public init(totalMs: Int64, iterationCount: Int = 1) {
        self.totalMs = totalMs
        self.iterationCount = iterationCount
    }
}
