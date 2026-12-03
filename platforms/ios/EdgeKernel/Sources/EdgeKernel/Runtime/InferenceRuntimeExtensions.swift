import EdgeKernelCore

// Re-export runtime types for ergonomic SDK-layer imports.
public typealias InferenceRuntime = EdgeKernelCore.InferenceRuntime
public typealias InferenceSession = EdgeKernelCore.InferenceSession
public typealias RuntimeDiagnostics = EdgeKernelCore.RuntimeDiagnostics
public typealias RuntimeSnapshot = EdgeKernelCore.RuntimeSnapshot
public typealias RuntimeMetrics = EdgeKernelCore.RuntimeMetrics
public typealias RuntimeEventRecord = EdgeKernelCore.RuntimeEventRecord
public typealias SessionOptions = EdgeKernelCore.SessionOptions
public typealias SessionMetadata = EdgeKernelCore.SessionMetadata
public typealias ExecutionPriority = EdgeKernelCore.ExecutionPriority
public typealias MemoryPressureLevel = EdgeKernelCore.MemoryPressureLevel

/// Ergonomic extensions for `InferenceRuntime` (Tier-2 advanced runtime controls).
///
/// These extensions provide scoped session patterns and default-argument overloads
/// to reduce boilerplate for power users without requiring knowledge of runtime internals.
public extension InferenceRuntime {

    /// Creates a session with default `INTERACTIVE` priority and no additional options.
    ///
    /// Convenience overload — use the full `createSession(modelPath:options:)` for
    /// fine-grained control over priority, tagging, and background execution.
    func createSession(modelPath: String) -> InferenceSession {
        createSession(
            modelPath: modelPath,
            options: SessionOptions(
                priority: .interactive,
                tag: nil,
                backgroundExecution: false
            )
        )
    }

    /// Executes a scoped block with a managed session.
    ///
    /// The session is created before the block and automatically closed when the
    /// block exits, regardless of whether it throws. This is the recommended pattern
    /// for Tier-2 users who need explicit session control without manual lifecycle management.
    ///
    /// **Example:**
    /// ```swift
    /// let result = try runtime.withSession(modelPath: "model.task") { handle in
    ///     let connector = LiteRtLm.makeChatCompletion(session: handle.session, settings: settings)
    ///     return connector.runCompletion(history: history, settings: execSettings)
    /// }
    /// ```
    ///
    /// - Parameters:
    ///   - modelPath: The model path to bind the session to.
    ///   - options: Session configuration (priority, tag, background mode).
    ///   - body: A closure receiving the `SessionHandle`. The handle is valid only within this scope.
    /// - Returns: The value returned by `body`.
    func withSession<T>(
        modelPath: String,
        options: SessionOptions = SessionOptions(
            priority: .interactive,
            tag: nil,
            backgroundExecution: false
        ),
        body: (SessionHandle) throws -> T
    ) rethrows -> T {
        let handle = SessionHandle(createSession(modelPath: modelPath, options: options))
        defer { handle.close() }
        return try body(handle)
    }
}
