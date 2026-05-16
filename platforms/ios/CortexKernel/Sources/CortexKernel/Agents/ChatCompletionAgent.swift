/// Conversational agent backed by an on-device chat-completion connector.
///
/// Maintains an internal ``ChatHistory`` across turns. System ``instructions`` are
/// injected as the first message on the first invocation.
///
/// ```swift
/// let agent = ChatCompletionAgent(kernel: kernel, instructions: "You are a helpful assistant.")
/// let response = try agent.invoke("Hello")
/// print(response.text)
/// ```
public final class ChatCompletionAgent {
    public let kernel: CortexKernel
    public let name: String
    public let instructions: String

    private let history = ChatHistory()

    public init(
        kernel: CortexKernel,
        name: String = "Agent",
        instructions: String = ""
    ) {
        self.kernel = kernel
        self.name = name
        self.instructions = instructions
    }

    /// Send `userMessage` to the model and return the assistant reply.
    ///
    /// On the first call, ``instructions`` (if non-empty) are inserted as a system
    /// message before the user turn. All turns accumulate in the internal history,
    /// enabling multi-turn conversations.
    ///
    /// - Parameters:
    ///   - userMessage: Text from the user.
    ///   - options: Per-call inference settings.
    /// - Returns: ``AgentResponse`` containing the assistant's reply text.
    /// - Throws: ``ServiceNotFoundError`` if no connector is registered,
    ///           or any error thrown by the connector.
    public func invoke(
        _ userMessage: String,
        options: AgentInvokeOptions = AgentInvokeOptions()
    ) throws -> AgentResponse {
        if history.messages.isEmpty && !instructions.isEmpty {
            history.addSystemMessage(instructions)
        }
        history.addUserMessage(userMessage)

        let connector = try kernel.getRequiredService((any ChatCompletionConnector).self)
        let contents = try connector.runCompletion(
            messages: history.messages,
            settings: options.executionSettings
        )

        let text = contents.map(\.content).joined()
        history.addAssistantMessage(text)

        return AgentResponse(text: text, modelId: contents.first?.modelId)
    }

    /// Render `template` with `variables` and send the result as a user message.
    ///
    /// Convenience overload — equivalent to `invoke(template.render(variables), options: options)`.
    ///
    /// - Parameters:
    ///   - template:  Prompt template to render.
    ///   - variables: Values substituted into `{{key}}` placeholders.
    ///   - options:   Per-call inference settings.
    /// - Returns: ``AgentResponse`` containing the assistant's reply text.
    /// - Throws: Any error thrown by the underlying `invoke(_:options:)`.
    public func invoke(
        template: KernelPromptTemplate,
        variables: [String: Any] = [:],
        options: AgentInvokeOptions = AgentInvokeOptions()
    ) throws -> AgentResponse {
        try invoke(template.render(variables), options: options)
    }

    /// Send `userMessage` to the model and stream the assistant reply token by token.
    ///
    /// The returned stream emits ``AgentStreamingChunk`` values as tokens arrive.
    /// The last chunk has ``AgentStreamingChunk/isFinal`` == `true`.
    /// The assembled response is committed to internal history when the stream finishes
    /// (or is cancelled), preserving multi-turn coherence.
    ///
    /// ```swift
    /// for try await chunk in agent.invokeStreaming("Write a haiku") {
    ///     print(chunk.textDelta, terminator: "")
    /// }
    /// ```
    ///
    /// - Parameters:
    ///   - userMessage: Text from the user.
    ///   - options: Per-call inference settings.
    /// - Returns: `AsyncThrowingStream` of ``AgentStreamingChunk``s.
    /// - Throws: ``ServiceNotFoundError`` if no connector is registered.
    public func invokeStreaming(
        _ userMessage: String,
        options: AgentInvokeOptions = AgentInvokeOptions()
    ) throws -> AsyncThrowingStream<AgentStreamingChunk, Error> {
        if history.messages.isEmpty && !instructions.isEmpty {
            history.addSystemMessage(instructions)
        }
        history.addUserMessage(userMessage)

        let connector = try kernel.getRequiredService((any ChatCompletionConnector).self)
        let messages = history.messages
        let settings = options.executionSettings

        return AsyncThrowingStream { continuation in
            Task {
                var assembled = ""
                do {
                    for try await chunk in connector.runCompletionStreaming(messages: messages, settings: settings) {
                        if !chunk.textDelta.isEmpty { assembled += chunk.textDelta }
                        continuation.yield(
                            AgentStreamingChunk(
                                textDelta: chunk.textDelta,
                                isFinal: chunk.isFinal,
                                modelId: chunk.modelId
                            )
                        )
                        if chunk.isFinal { break }
                    }
                    self.history.addAssistantMessage(assembled)
                    continuation.finish()
                } catch {
                    self.history.addAssistantMessage(assembled)
                    continuation.finish(throwing: error)
                }
            }
        }
    }

    /// Render `template` with `variables` and stream the result.
    ///
    /// Convenience overload — equivalent to `invokeStreaming(template.render(variables), options: options)`.
    public func invokeStreaming(
        template: KernelPromptTemplate,
        variables: [String: Any] = [:],
        options: AgentInvokeOptions = AgentInvokeOptions()
    ) throws -> AsyncThrowingStream<AgentStreamingChunk, Error> {
        try invokeStreaming(template.render(variables), options: options)
    }
}
