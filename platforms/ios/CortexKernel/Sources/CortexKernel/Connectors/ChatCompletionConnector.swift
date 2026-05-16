@preconcurrency import CortexKernelCore

// Re-export Core types so SDK consumers only need `import CortexKernel`.
public typealias ChatMessage = CortexKernelCore.ChatMessage
public typealias ChatRole = CortexKernelCore.ChatRole
public typealias ContentPart = CortexKernelCore.ContentPart
public typealias ContentPartType = CortexKernelCore.ContentPartType
public typealias ExecutionSettings = CortexKernelCore.ExecutionSettings
public typealias FinishReason = CortexKernelCore.FinishReason
public typealias InferenceResult = CortexKernelCore.InferenceResult
public typealias ModelInfo = CortexKernelCore.ModelInfo
public typealias StreamChunk = CortexKernelCore.StreamChunk
public typealias TokenUsage = CortexKernelCore.TokenUsage
public typealias ToolCall = CortexKernelCore.ToolCall
public typealias ToolDefinition = CortexKernelCore.ToolDefinition
public typealias ToolParameter = CortexKernelCore.ToolParameter
public typealias ToolParameterType = CortexKernelCore.ToolParameterType
public typealias ToolResult = CortexKernelCore.ToolResult

/// CortexKernel-layer contract for chat-completion backends.
///
/// Implementors use Core types (`ChatMessage`, `ExecutionSettings`, `InferenceResult`,
/// `StreamChunk`) directly. Streaming is surfaced as `AsyncThrowingStream<StreamChunk, Error>`
/// rather than the Core `StreamingListener` callback to match Swift concurrency idioms.
public protocol ChatCompletionConnector: AnyObject, Sendable {

    /// Blocking (non-streaming) completion.
    func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult

    /// Streaming completion emitting incremental `StreamChunk` values.
    ///
    /// A default implementation is provided: it calls `runCompletion` and wraps the
    /// result in a two-chunk stream (text + final sentinel). Override this for native
    /// streaming backends.
    func runCompletionStreaming(
        messages: [ChatMessage],
        settings: ExecutionSettings
    ) -> AsyncThrowingStream<StreamChunk, Error>

    /// Returns a descriptor for the connected model.
    func fetchModelInfo() -> ModelInfo
}

public extension ChatCompletionConnector {
    func runCompletionStreaming(
        messages: [ChatMessage],
        settings: ExecutionSettings
    ) -> AsyncThrowingStream<StreamChunk, Error> {
        // Capture values before closure to avoid Sendable issues with Core types
        let messages = messages
        let settings = settings
        let self_ = self
        return AsyncThrowingStream { continuation in
            do {
                let result = try self_.runCompletion(messages: messages, settings: settings)
                var index: Int32 = 0
                if !result.text.isEmpty {
                    continuation.yield(StreamChunk(text: result.text, index: index, metadata: [:]))
                    index += 1
                }
                continuation.yield(
                    StreamChunk(text: "", index: index, finishReason: result.finishReason, metadata: [:])
                )
                continuation.finish()
            } catch {
                continuation.finish(throwing: error)
            }
        }
    }
}

/// Connector for generating dense embedding vectors from text.
public protocol EmbeddingConnector: AnyObject, Sendable {
    func generateEmbedding(text: String) -> [Float]
    func generateEmbeddings(texts: [String]) -> [[Float]]
    func fetchModelInfo() -> ModelInfo
}

// MARK: - Backward-compatible deprecated types

/// Legacy streaming chunk type retained for migration.
@available(*, deprecated, renamed: "StreamChunk", message: "Use CortexKernelCore.StreamChunk directly.")
public struct StreamingChunk: Sendable {
    public let textDelta: String
    public let isFinal: Bool
    public let modelId: String?

    public init(textDelta: String, isFinal: Bool = false, modelId: String? = nil) {
        self.textDelta = textDelta
        self.isFinal = isFinal
        self.modelId = modelId
    }
}
