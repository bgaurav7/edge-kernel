import Foundation
import LiteKernelCore

/// A lifecycle-managing wrapper for an `InferenceSession`.
///
/// When the handle is deinitialized, `session.close()` is called, releasing KV
/// cache residency and model pool resources. Release then depends on when the
/// last reference goes away; use `withSession` to close at a known point.
///
/// **Tier-2 usage:**
/// ```swift
/// let handle = SessionHandle(runtime.createSession(
///     modelPath: modelPath,
///     options: SessionOptions(priority: .interactive, tag: nil, backgroundExecution: false)
/// ))
///
/// let connector = LiteRtLm.makeChatCompletion(session: handle.session, settings: aiSettings)
/// ```
///
/// Prefer `InferenceRuntime.withSession(_:options:body:)` for scoped usage.
public final class SessionHandle: @unchecked Sendable {

    /// The underlying runtime session.
    public let session: InferenceSession

    private let lock = NSLock()
    private var closed = false

    public init(_ session: InferenceSession) {
        self.session = session
    }

    /// Closes the session once. Later calls, and the release of the handle, do nothing.
    public func close() {
        lock.lock()
        let first = !closed
        closed = true
        lock.unlock()
        if first { session.close() }
    }

    deinit {
        close()
    }
}
