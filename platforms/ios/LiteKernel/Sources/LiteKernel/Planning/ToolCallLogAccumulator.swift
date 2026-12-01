import Foundation

/// Thread-safe collector for tool-call audit records during streaming execution.
public final class ToolCallLogAccumulator: @unchecked Sendable {
    public private(set) var records: [ToolCallRecord] = []

    public init() {}

    public func reset() {
        records = []
    }

    public func append(_ record: ToolCallRecord) {
        records.append(record)
    }
}
