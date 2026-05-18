import Foundation

/// Thrown when `KernelBuilder.build()` detects an invalid configuration.
public struct KernelConfigurationError: LocalizedError, Sendable {
    public let message: String

    public init(_ message: String) {
        self.message = message
    }

    public var errorDescription: String? { message }
}
