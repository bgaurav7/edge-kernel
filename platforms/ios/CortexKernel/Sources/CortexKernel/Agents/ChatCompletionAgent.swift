import Foundation

/// Conversational agent backed by an on-device chat-completion connector.
///
/// Wraps ``CortexKernel`` to provide a stateful, turn-based conversation loop with
/// optional automatic function calling via registered plugins.
///
/// - Parameters:
///   - kernel: The kernel that supplies connector and plugin resolution.
///   - name: Human-readable agent name (surfaced in multi-agent scenarios).
///   - instructions: System prompt / persona instructions for this agent.
public final class ChatCompletionAgent {
    public let kernel: CortexKernel
    public let name: String
    public let instructions: String

    public init(
        kernel: CortexKernel,
        name: String = "Agent",
        instructions: String = ""
    ) {
        self.kernel = kernel
        self.name = name
        self.instructions = instructions
    }

    // TODO(MVP): invoke(history:settings:) -> AsyncThrowingStream<StreamingChatMessageContent, Error>
    // TODO(MVP): auto function-calling loop with AutoFunctionCalling
}
