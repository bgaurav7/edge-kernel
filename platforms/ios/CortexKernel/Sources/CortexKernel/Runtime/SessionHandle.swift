import CortexKernelCore

/// A lifecycle-managing wrapper for an `InferenceSession`.
///
/// `SessionHandle` ensures deterministic session cleanup in Swift, where ARC
/// garbage collection timing is not guaranteed for Gluecodium-generated objects.
/// When the handle is deinitialized, `session.close()` is called automatically,
/// releasing KV cache residency and model pool resources.
///
/// **Tier-2 usage:**
/// ```swift
/// let handle = SessionHandle(runtime.createSession(
///     modelPath: modelPath,
///     options: SessionOptions(priority: .interactive, keepAliveSeconds: nil, tag: nil, backgroundExecution: false)
/// ))
/// defer { } // handle.deinit calls close() automatically
///
/// let connector = LiteRtLm.makeChatCompletion(session: handle.session, settings: aiSettings)
/// ```
///
/// Prefer `InferenceRuntime.withSession(_:options:body:)` for scoped usage.
public final class SessionHandle: @unchecked Sendable {

    /// The underlying runtime session.
    public let session: InferenceSession

    public init(_ session: InferenceSession) {
        self.session = session
    }

    deinit {
        session.close()
    }
}
