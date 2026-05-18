import CortexKernelCore

/// Static factory helpers for common ``CortexKernel`` configurations.
///
/// Prefer ``CortexKernel/builder()`` for full control; use these for quick setup
/// in samples and tests.
public enum KernelFactory {

    public static func createWithConnector(
        _ connector: any ChatCompletionConnector
    ) throws -> CortexKernel {
        try KernelBuilder().withChatCompletion(connector).build()
    }
}
