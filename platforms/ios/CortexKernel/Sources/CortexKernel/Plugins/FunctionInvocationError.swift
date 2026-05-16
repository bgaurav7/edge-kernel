/// Thrown when a ``KernelFunctionDefinition`` handler throws an unexpected error.
public struct FunctionInvocationError: Error, Sendable {
    public let message: String
    public let underlyingError: (any Error)?
    public var localizedDescription: String { message }

    public init(message: String, underlyingError: (any Error)? = nil) {
        self.message = message
        self.underlyingError = underlyingError
    }
}
