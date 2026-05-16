import Foundation

/// Drives the automatic tool-call dispatch loop.
///
/// When the model returns a tool-call response, ``AutoFunctionCalling`` resolves the
/// target function from ``PluginRegistry``, invokes it, injects the result back into
/// the conversation, and re-submits until the model produces a final text response
/// or the maximum iteration limit is reached.
public final class AutoFunctionCalling {
    public let maxIterations: Int

    public init(maxIterations: Int = 10) {
        self.maxIterations = maxIterations
    }

    // TODO(MVP): invoke(toolCalls:registry:) async throws -> [ToolResult]
    // TODO(MVP): guard against infinite loops with iteration counter
}
