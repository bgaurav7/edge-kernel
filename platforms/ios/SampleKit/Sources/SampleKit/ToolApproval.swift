import EdgeKernel
import Foundation

/// A tool call waiting for the user.
public struct ToolRequest: Identifiable, Sendable, Equatable {
    public let id: Int
    public let name: String
    public let arguments: [String: String]
}

/// Asks the user before a tool runs. `filter` blocks the calling thread until `answer` or `close`,
/// so run the agent off the main thread and off the Swift concurrency pool.
/// Anything but an explicit "allow" declines.
public final class ToolApproval: @unchecked Sendable {
    public static let declined = "The user declined this tool call."

    private let condition = NSCondition()
    private var nextId = 0
    private var waiting: ToolRequest?
    private var decision: Bool?
    private var closed = false
    private var observer: (@Sendable (ToolRequest?) -> Void)?

    public init() {}

    public var pending: ToolRequest? {
        condition.withLock { waiting }
    }

    /// Called on the agent's thread each time the waiting request changes.
    public func onChange(_ observer: @escaping @Sendable (ToolRequest?) -> Void) {
        condition.withLock { self.observer = observer }
    }

    public var filter: FunctionFilter {
        { [self] call, next in
            guard ask(name: call.name, arguments: call.arguments) else { return .failure(Self.declined) }
            return try next(call)
        }
    }

    /// Ignored unless `id` is the request that is waiting now.
    public func answer(_ id: Int, allow: Bool) {
        condition.withLock {
            guard waiting?.id == id, decision == nil else { return }
            decision = allow
            condition.broadcast()
        }
    }

    /// Declines the waiting call and every later one.
    public func close() {
        condition.withLock {
            closed = true
            condition.broadcast()
        }
    }

    private func ask(name: String, arguments: [String: String]) -> Bool {
        condition.lock()
        guard !closed, waiting == nil else {
            condition.unlock()
            return false
        }
        nextId += 1
        let request = ToolRequest(id: nextId, name: name, arguments: arguments)
        waiting = request
        decision = nil
        let notify = observer
        condition.unlock()
        notify?(request)

        condition.lock()
        while decision == nil && !closed { condition.wait() }
        let allowed = !closed && decision == true
        waiting = nil
        decision = nil
        condition.unlock()
        notify?(nil)
        return allowed
    }
}
