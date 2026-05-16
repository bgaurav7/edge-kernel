import CortexKernel
import Foundation

/// Simulated connector for Phase 2 demo. Swap in AppContainer for a real connector.
final class StubConnector: ChatCompletionConnector {
    static let modelId = "stub-v1"
    static let connectorName = "StubConnector (demo)"

    private let replies = [
        "Hello! I'm a stub connector. Connect a real LiteRT-LM model to enable on-device AI.",
        "CortexKernel Phase 2 is working. ChatCompletionAgent is managing this conversation.",
        "Multi-turn history is active — I remember our previous messages within this session.",
        "This is a simulated response. Plug in a real ChatCompletionConnector for live inference.",
        "The kernel, service registry, and agent layer are all wired up correctly.",
    ]
    private var index = 0

    func runCompletion(
        messages: [ChatMessage],
        settings: ExecutionSettings
    ) throws -> [ChatMessageContent] {
        let reply = replies[index % replies.count]
        index += 1
        return [ChatMessageContent(content: reply, modelId: Self.modelId)]
    }
}
