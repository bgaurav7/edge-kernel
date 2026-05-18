import CortexKernelCore
import Foundation

private final class CompletionCollector: StreamingListener, @unchecked Sendable {
    private var text = ""
    private var toolCalls: [ToolCall] = []
    private var toolAssembler = ToolCallChunkAssembler()
    private var finishReason: FinishReason = .other
    private var metadata: [String: String] = [:]
    private var usage: TokenUsage?
    private var index: Int32 = 0

    func onChunk(chunk: StreamChunk) {
        if !chunk.text.isEmpty {
            text += chunk.text
        }
        if let tcChunk = chunk.toolCallChunk {
            _ = toolAssembler.processChunk(tcChunk)
        }
        if let fr = chunk.finishReason {
            finishReason = fr
        }
        for (key, value) in chunk.metadata {
            metadata[key] = value
        }
        index = max(index, chunk.index + 1)
    }

    func onComplete(usage: TokenUsage?) {
        self.usage = usage
    }

    func onError(message: String) {}

    func finish() -> InferenceResult {
        let assembled = toolAssembler.finalizeInference()
        if !assembled.isEmpty {
            toolCalls = assembled
            finishReason = .toolCall
        }
        return assembleInferenceResult(
            text: text,
            toolCalls: toolCalls,
            finishReason: finishReason,
            metadata: metadata,
            usage: usage
        )
    }
}

public extension ChatCompletionConnector {
    /// Default blocking completion built from callback streaming when only streaming is implemented.
    func runCompletion(
        history: [ChatMessage],
        settings: ExecutionSettings
    ) -> InferenceResult {
        let collector = CompletionCollector()
        runCompletionStreaming(history: history, settings: settings, listener: collector)
        return collector.finish()
    }

    /// Default callback streaming built from blocking completion when only that path is implemented.
    func runCompletionStreaming(
        history: [ChatMessage],
        settings: ExecutionSettings,
        listener: any StreamingListener
    ) {
        let result = runCompletion(history: history, settings: settings)
        for chunk in inferenceResultToStreamChunks(result) {
            listener.onChunk(chunk: chunk)
        }
        listener.onComplete(usage: result.usage)
    }

    /// Converts callback-based streaming to an `AsyncThrowingStream`.
    func runCompletionStreaming(
        history: [ChatMessage],
        settings: ExecutionSettings
    ) -> AsyncThrowingStream<StreamChunk, Error> {
        runCompletionStreamingAsync(history: history, settings: settings)
    }

    /// Idiomatic alias for ``runCompletionStreaming(history:settings:)``.
    func runCompletionStreamingAsync(
        history: [ChatMessage],
        settings: ExecutionSettings
    ) -> AsyncThrowingStream<StreamChunk, Error> {
        AsyncThrowingStream { continuation in
            continuation.onTermination = { @Sendable _ in
                // Cooperative cancel: native connectors may ignore this; stream still finishes promptly.
            }
            let listener = StreamingListenerBridge(
                onChunk: { chunk in
                    continuation.yield(chunk)
                },
                onComplete: { usage in
                    if let usage {
                        // Emit final usage as a metadata-only chunk if provided
                        continuation.yield(StreamChunk(text: "", index: -1, metadata: usage.toStreamingMetadata()))
                    }
                    continuation.finish()
                },
                onError: { message in
                    let detail = message.isEmpty
                        ? "Native connector returned an error during streaming."
                        : message
                    continuation.finish(throwing: NSError(
                        domain: "CortexKernel",
                        code: -1,
                        userInfo: [NSLocalizedDescriptionKey: detail]
                    ))
                }
            )
            
            self.runCompletionStreaming(history: history, settings: settings, listener: listener)
        }
    }
}

/// A simple bridge that implements `StreamingListener` by calling closures.
private final class StreamingListenerBridge: StreamingListener {
    private let onChunk: (StreamChunk) -> Void
    private let onComplete: (TokenUsage?) -> Void
    private let onError: (String) -> Void

    init(
        onChunk: @escaping (StreamChunk) -> Void,
        onComplete: @escaping (TokenUsage?) -> Void,
        onError: @escaping (String) -> Void
    ) {
        self.onChunk = onChunk
        self.onComplete = onComplete
        self.onError = onError
    }

    func onChunk(chunk: StreamChunk) {
        onChunk(chunk)
    }

    func onComplete(usage: TokenUsage?) {
        onComplete(usage)
    }

    func onError(message: String) {
        onError(message)
    }
}
