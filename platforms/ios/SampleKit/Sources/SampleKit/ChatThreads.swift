import EdgeKernel

/// One chat conversation: its runtime thread and a kernel whose connector uses that thread's session.
public struct ChatThread {
    public let thread: AgentThread
    public let kernel: Kernel

    public init(thread: AgentThread, kernel: Kernel) {
        self.thread = thread
        self.kernel = kernel
    }
}

/// Holds the current chat thread. A new conversation closes the old thread and starts a clean one.
public final class ChatThreads {
    private let make: () throws -> ChatThread
    public private(set) var current: ChatThread

    public init(make: @escaping () throws -> ChatThread) throws {
        self.make = make
        current = try make()
    }

    /// Stops this chat's requests only. The thread stays open.
    public func cancel() { current.thread.cancel() }

    @discardableResult
    public func startNew() throws -> ChatThread {
        // Make the new thread first: if that throws, the current conversation stays usable.
        let next = try make()
        current.thread.close()
        current = next
        return next
    }
}
