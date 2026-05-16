/// Result of a single ``ChatCompletionAgent/invoke(_:options:)`` call.
public struct AgentResponse: Sendable {
    /// Concatenated text from all content blocks returned by the connector.
    public let text: String
    /// Optional identifier of the model that produced the response.
    public let modelId: String?

    public init(text: String, modelId: String? = nil) {
        self.text = text
        self.modelId = modelId
    }
}
