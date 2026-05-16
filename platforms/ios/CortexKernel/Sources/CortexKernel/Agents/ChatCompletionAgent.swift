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
}
