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
}
