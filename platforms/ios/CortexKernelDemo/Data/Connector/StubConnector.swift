import CortexKernel
import Foundation

/// Simulated connector for demo builds. Swap in AppContainer for a real connector.
final class StubConnector: ChatCompletionConnector {
    static let modelId = "stub-v1"
    static let connectorName = "StubConnector (demo)"
    private static let wordDelayNs: UInt64 = 60_000_000 // 60 ms per word

    private let replies = [
        "Hello! I'm a stub connector. Connect a real LiteRT-LM model to enable on-device AI.",
        "CortexKernel Phase 6 is streaming! Chunks arrive token-by-token as the model generates them.",
        "Multi-turn history is active — I remember our previous messages within this session.",
        "This is a simulated streaming response. Plug in a real connector for live inference.",
        "The kernel, service registry, agent, and streaming layer are all wired up correctly.",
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

    /// Word-by-word streaming simulation — emits one word every 60 ms.
    func runCompletionStreaming(
        messages: [ChatMessage],
        settings: ExecutionSettings
    ) -> AsyncThrowingStream<StreamingChunk, Error> {
        let reply = replies[index % replies.count]
        index += 1
        let words = reply.components(separatedBy: " ")
        let modelId = Self.modelId
        let delay = Self.wordDelayNs

        return AsyncThrowingStream { continuation in
            Task {
                for (i, word) in words.enumerated() {
                    let delta = i == 0 ? word : " \(word)"
                    continuation.yield(StreamingChunk(textDelta: delta))
                    try await Task.sleep(nanoseconds: delay)
                }
                continuation.yield(StreamingChunk(textDelta: "", isFinal: true, modelId: modelId))
                continuation.finish()
            }
        }
    }
}
