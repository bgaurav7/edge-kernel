import Foundation
import EdgeKernelCore

/// One conversation: a runtime session and the history that goes with it.
///
/// Build the connector from `session` (`LiteRtLm.makeChatCompletion(session: thread.session, settings: settings)`)
/// and give the agent `history`. Only requests made through `session` are stopped by `cancel()`.
///
/// The session's `agentScopeTag` is `id` unless `options` already has one, so
/// `cancelAgentScope(scopeTag: id)` reaches this thread too.
public final class AgentThread: @unchecked Sendable {

    public let id: String
    public let history: ChatHistory
    private let handle: SessionHandle

    public var session: InferenceSession { handle.session }

    public init(
        runtime: InferenceRuntime,
        modelPath: String,
        id: String = UUID().uuidString,
        options: SessionOptions = SessionOptions(priority: .interactive, tag: nil, backgroundExecution: false),
        history: ChatHistory = ChatHistory()
    ) {
        var scoped = options
        scoped.agentScopeTag = scoped.agentScopeTag ?? id
        self.id = id
        self.history = history
        self.handle = SessionHandle(runtime.createSession(modelPath: modelPath, options: scoped))
    }

    /// Cancels in-flight requests. The thread stays usable.
    public func cancel() { session.cancel() }

    /// Closes the session once. Releasing the thread also closes it.
    public func close() { handle.close() }
}
