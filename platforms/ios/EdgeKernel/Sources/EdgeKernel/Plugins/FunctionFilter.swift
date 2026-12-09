@preconcurrency import EdgeKernelCoreKit
import Foundation

/// Intercepts a tool call before the model's requested function runs.
///
/// A filter may approve (call `next`), block (return `.failure` without calling
/// `next`), log, or rewrite the call. Calling `next` looks up and runs the
/// function named by the call it is given, with that call's arguments —
/// including the "Plugin or function not found" error for unknown names. If a
/// filter throws, the tool result is an error and the function does not run
/// (unless that filter already called `next`).
///
/// The first registered filter is the outermost.
public typealias FunctionFilter = @Sendable (_ call: ToolCall, _ next: (ToolCall) throws -> FunctionResult) throws -> FunctionResult
