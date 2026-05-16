import Foundation

/// Inference parameters forwarded to the backend on each completion request.
public struct ExecutionSettings: Sendable {
    public var maxTokens: Int?
    public var temperature: Double?
    public var topP: Double?
    public var tools: [ToolDefinition]

    public init(
        maxTokens: Int? = nil,
        temperature: Double? = nil,
        topP: Double? = nil,
        tools: [ToolDefinition] = []
    ) {
        self.maxTokens = maxTokens
        self.temperature = temperature
        self.topP = topP
        self.tools = tools
    }
}

/// A single content block returned by the model (legacy convenience).
@available(*, deprecated, message: "Use InferenceResult instead. ChatMessageContent will be removed in v0.2.0.")
public struct ChatMessageContent: Sendable {
    public let content: String
    public let modelId: String?

    public init(content: String, modelId: String? = nil) {
        self.content = content
        self.modelId = modelId
    }
}

/// A single incremental token chunk emitted from streaming completion.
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

/// Contract for on-device (or remote) chat-completion backends.
public protocol ChatCompletionConnector: AnyObject, Sendable {
    func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult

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
                let result = try runCompletion(messages: messages, settings: settings)
                let text = result.text ?? ""
                if !text.isEmpty {
                    continuation.yield(StreamingChunk(textDelta: text))
                }
                continuation.yield(StreamingChunk(textDelta: "", isFinal: true, modelId: result.modelId))
                continuation.finish()
            } catch {
                continuation.finish(throwing: error)
            }
        }
    }
}
