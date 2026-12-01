import LiteKernelCoreKit

/// Static factory helpers for common ``Kernel`` configurations.
///
/// Prefer ``Kernel/builder()`` for full control; use these for quick setup
/// in samples and tests.
public enum KernelFactory {

    public static func createWithConnector(
        _ connector: any ChatCompletionConnector
    ) throws -> Kernel {
        try KernelBuilder().withChatCompletion(connector).build()
    }
}
