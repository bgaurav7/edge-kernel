/// Outcome of a ``KernelFunctionDefinition`` invocation.
///
/// Use `.success(value)` for a successful result and `.failure(message)` for a
/// logical error that the caller should surface (e.g. invalid argument).
/// Unexpected throws from handlers are caught by
/// direct ``KernelFunctionDefinition/invoke(arguments:)`` and wrapped in
/// ``FunctionInvocationError`` instead.
public enum FunctionResult: Sendable {
    /// Successful invocation; `value` is the string output (injected into the LLM turn).
    case success(String)
    /// Logical failure; `message` describes the reason.
    case failure(String)

    public var isSuccess: Bool {
        if case .success = self { return true }
        return false
    }

    /// Returns the value or `nil` if this is a `.failure`.
    public var value: String? {
        if case .success(let v) = self { return v }
        return nil
    }

    /// Returns the value or throws ``FunctionInvocationError`` if this is a `.failure`.
    public func getOrThrow() throws -> String {
        switch self {
        case .success(let v): return v
        case .failure(let msg): throw FunctionInvocationError(message: msg)
        }
    }

    public var description: String {
        switch self {
        case .success(let v): return v
        case .failure(let msg): return "Error: \(msg)"
        }
    }
}
