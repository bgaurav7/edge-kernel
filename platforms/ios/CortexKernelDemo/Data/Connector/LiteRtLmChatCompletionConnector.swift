import CortexKernel
import CortexKernelAiLiteRtLm
import CortexKernelCore
import Foundation

/// Adapts Core `LiteRtLmChatCompletion` to the SDK `ChatCompletionConnector` protocol.
/// Protocol conformance is in `LiteRtLmChatCompletionConnector+SDK.swift`.
final class LiteRtLmChatCompletionConnector: @unchecked Sendable {

    nonisolated func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
        let engine = try LiteRtLmConnectorFactory.chatCompletion()
        return engine.runCompletion(history: messages, settings: settings)
    }

    nonisolated func runCompletionStreaming(
        messages: [ChatMessage],
        settings: ExecutionSettings
    ) -> AsyncThrowingStream<StreamChunk, Error> {
        AsyncThrowingStream { continuation in
            Task {
                do {
                    let engine = try LiteRtLmConnectorFactory.chatCompletion()
                    try await runStreamingAsync(
                        engine: engine,
                        history: messages,
                        settings: settings
                    ) { chunk in
                        continuation.yield(chunk)
                    }
                    continuation.finish()
                } catch {
                    continuation.finish(throwing: error)
                }
            }
        }
    }

    nonisolated func fetchModelInfo() -> ModelInfo {
        (try? LiteRtLmConnectorFactory.chatCompletion().fetchModelInfo())
            ?? ModelInfo(modelId: "litertlm-unavailable", attributes: [:])
    }
}
