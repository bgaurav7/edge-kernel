@preconcurrency import EdgeKernelCoreKit
import Foundation

/// What an `InvokeFilter` sees and may change: the user prompt and the invoke options.
public struct InvokeContext: @unchecked Sendable {
    public var prompt: String
    public var options: AgentInvokeOptions

    public init(prompt: String, options: AgentInvokeOptions) {
        self.prompt = prompt
        self.options = options
    }
}

/// Wraps one `ChatCompletionAgent.invoke`: runs before the model, sees the answer after.
///
/// Call `next` to continue (with the same or a changed context). Return without calling it to
/// block: the model is not called and the history is not touched; use `blockedResponse(_:)` to
/// build the reply. A filter that throws also stops the invoke and the error reaches the caller.
/// The first registered filter is the outermost. Streaming invokes are not filtered.
public typealias InvokeFilter = @Sendable (_ context: InvokeContext, _ next: (InvokeContext) throws -> AgentResponse) throws -> AgentResponse

/// A reply for a blocked invoke: `reason` is the text; no model ran.
public func blockedResponse(_ reason: String) -> AgentResponse {
    AgentResponse(result: makeInferenceResult(text: reason))
}

/// Calling `next` a second time inside one invoke filter. Each filter may continue the chain once.
public struct InvokeFilterUsageError: Error, LocalizedError {
    public init() {}
    public var errorDescription: String? { "InvokeFilter next() must be called at most once per invoke." }
}

/// `invokeStreaming` was called on a kernel with invoke filters. Use `invoke` there.
public struct StreamingNotFilteredError: Error, LocalizedError {
    public var errorDescription: String? { "Streaming is not filtered: use invoke() on a kernel with invoke filters." }
}
