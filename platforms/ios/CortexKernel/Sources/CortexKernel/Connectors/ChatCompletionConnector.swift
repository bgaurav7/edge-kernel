/// Inference parameters forwarded to the backend on each completion request.
///
/// All fields are optional; unset values defer to the connector's own defaults.
public struct ExecutionSettings: Sendable {
    public var maxTokens: Int?
    public var temperature: Double?
    public var topP: Double?

    public init(
        maxTokens: Int? = nil,
        temperature: Double? = nil,
        topP: Double? = nil
    ) {
        self.maxTokens = maxTokens
        self.temperature = temperature
        self.topP = topP
    }
}

/// A single content block returned by the model.
///
/// For Phase 1, only text completions are produced. Future phases add tool-call
/// and streaming variants.
public struct ChatMessageContent: Sendable {
    public let content: String
    public let modelId: String?

    public init(content: String, modelId: String? = nil) {
        self.content = content
        self.modelId = modelId
    }
}

/// A single incremental token chunk emitted from ``ChatCompletionConnector/runCompletionStreaming(messages:settings:)``.
public struct StreamingChunk: Sendable {
    /// Partial text fragment. Empty on the final sentinel.
    public let textDelta: String
    /// `true` on the last chunk; signals end of stream.
    public let isFinal: Bool
    /// Connector-reported model identifier, present on the final chunk.
    public let modelId: String?

    public init(textDelta: String, isFinal: Bool = false, modelId: String? = nil) {
        self.textDelta = textDelta
        self.isFinal = isFinal
        self.modelId = modelId
    }
}

/// Contract for on-device (or remote) chat-completion backends.
///
/// The primary implementation lives in `CortexKernelCore` and wraps the
/// LiteRT-LM / LimeIDL C++ layer via Gluecodium-generated Swift bindings.
/// This protocol keeps `CortexKernel` free of native dependencies at the API boundary.
public protocol ChatCompletionConnector: AnyObject {

    /// Run a single completion turn and return all response content blocks.
    func runCompletion(
        messages: [ChatMessage],
        settings: ExecutionSettings
    ) throws -> [ChatMessageContent]

    /// Stream a completion turn as an `AsyncThrowingStream` of ``StreamingChunk``s.
    ///
    /// The default implementation wraps ``runCompletion(messages:settings:)`` in a
    /// single-chunk stream so non-streaming connectors work automatically.
    /// Override for true token-by-token streaming.
    func runCompletionStreaming(
        messages: [ChatMessage],
        settings: ExecutionSettings
    ) -> AsyncThrowingStream<StreamingChunk, Error>
}

public extension ChatCompletionConnector {
    func runCompletionStreaming(
        messages: [ChatMessage],
        settings: ExecutionSettings
    ) -> AsyncThrowingStream<StreamingChunk, Error> {
        AsyncThrowingStream { continuation in
            do {
                let contents = try runCompletion(messages: messages, settings: settings)
                let text = contents.map(\.content).joined()
                if !text.isEmpty {
                    continuation.yield(StreamingChunk(textDelta: text))
                }
                continuation.yield(StreamingChunk(textDelta: "", isFinal: true, modelId: contents.first?.modelId))
                continuation.finish()
            } catch {
                continuation.finish(throwing: error)
            }
        }
    }
}
