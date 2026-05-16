import Foundation

/// Conversational agent backed by an on-device chat-completion connector.
public final class ChatCompletionAgent: @unchecked Sendable {
    public let kernel: CortexKernel
    public let name: String
    public let instructions: String

    private let history = ChatHistory()

    /// Tool invocations from the most recent ``invoke`` or ``invokeStreaming`` call.
    public private(set) var lastToolCallLog: [ToolCallRecord] = []

    public init(
        kernel: CortexKernel,
        name: String = "Agent",
        instructions: String = ""
    ) {
        self.kernel = kernel
        self.name = name
        self.instructions = instructions
    }

    public func invoke(
        _ userMessage: String,
        options: AgentInvokeOptions = AgentInvokeOptions(),
        plugins: PluginRegistry? = nil
    ) throws -> AgentResponse {
        if history.messages.isEmpty && !instructions.isEmpty {
            history.addSystemMessage(instructions)
        }
        history.addUserMessage(userMessage)

        let connector = try kernel.getRequiredService((any ChatCompletionConnector).self)
        let registry = plugins ?? kernel.plugins
        let startMs = Int64(Date().timeIntervalSince1970 * 1000)

        if registry.isEmpty {
            lastToolCallLog = []
            let result = try connector.runCompletion(messages: history.messages, settings: options.executionSettings)
            let text = result.text ?? ""
            history.addAssistantMessage(text)
            let elapsed = Int64(Date().timeIntervalSince1970 * 1000) - startMs
            return AgentResponse(
                text: text,
                modelId: result.modelId,
                diagnostics: AgentDiagnostics(
                    usage: result.usage,
                    thinking: result.thinkingContent,
                    timings: ExecutionTimings(totalMs: elapsed, iterationCount: 1)
                )
            )
        }

        let afc = AutoFunctionCalling(maxIterations: options.maxToolIterations)
        var log: [ToolCallRecord] = []
        let outcome = try afc.execute(
            history: history,
            connector: connector,
            plugins: registry,
            settings: options.executionSettings,
            outLog: &log
        )
        history.addAssistantMessage(outcome.text)
        lastToolCallLog = log
        let elapsed = Int64(Date().timeIntervalSince1970 * 1000) - startMs
        return AgentResponse(
            text: outcome.text,
            modelId: outcome.modelId,
            toolCallLog: log,
            diagnostics: AgentDiagnostics(
                usage: outcome.usage,
                toolCalls: log,
                thinking: outcome.thinkingContent,
                timings: ExecutionTimings(totalMs: elapsed, iterationCount: outcome.iterationCount)
            )
        )
    }

    public func invoke(
        template: KernelPromptTemplate,
        variables: [String: Any] = [:],
        options: AgentInvokeOptions = AgentInvokeOptions(),
        plugins: PluginRegistry? = nil
    ) throws -> AgentResponse {
        try invoke(template.render(variables), options: options, plugins: plugins)
    }

    public func invokeStreaming(
        _ userMessage: String,
        options: AgentInvokeOptions = AgentInvokeOptions(),
        plugins: PluginRegistry? = nil
    ) throws -> AsyncThrowingStream<AgentStreamingChunk, Error> {
        if history.messages.isEmpty && !instructions.isEmpty {
            history.addSystemMessage(instructions)
        }
        history.addUserMessage(userMessage)

        let connector = try kernel.getRequiredService((any ChatCompletionConnector).self)
        let registry = plugins ?? kernel.plugins
        let messages = history.messages
        let settings = options.executionSettings
        let history = self.history
        let maxToolIterations = options.maxToolIterations

        return AsyncThrowingStream { continuation in
            Task {
                var assembled = ""
                let logAccumulator = ToolCallLogAccumulator()
                do {
                    let chunkStream: AsyncThrowingStream<StreamingChunk, Error>
                    if registry.isEmpty {
                        chunkStream = connector.runCompletionStreaming(messages: messages, settings: settings)
                    } else {
                        let afc = AutoFunctionCalling(maxIterations: maxToolIterations)
                        chunkStream = afc.executeStreaming(
                            history: history,
                            connector: connector,
                            plugins: registry,
                            settings: settings,
                            logAccumulator: logAccumulator
                        )
                    }
                    for try await chunk in chunkStream {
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
                    self.lastToolCallLog = registry.isEmpty ? [] : logAccumulator.records
                    history.addAssistantMessage(assembled)
                    continuation.finish()
                } catch {
                    self.lastToolCallLog = logAccumulator.records
                    history.addAssistantMessage(assembled)
                    continuation.finish(throwing: error)
                }
            }
        }
    }

    /// Resets the agent's conversation history.
    ///
    /// Clears all accumulated ``ChatHistory`` messages, including any previously injected
    /// system instructions. The ``instructions`` property is retained and will be
    /// re-injected as a system message on the next ``invoke(_:options:plugins:)`` or
    /// ``invokeStreaming(_:options:plugins:)`` call.
    ///
    /// Safe to call repeatedly or on an already-empty history.
    ///
    /// ```swift
    /// agent.reset()   // start a fresh conversation
    /// ```
    public func reset() {
        history.clear()
        lastToolCallLog = []
    }

    public func invokeStreaming(
        template: KernelPromptTemplate,
        variables: [String: Any] = [:],
        options: AgentInvokeOptions = AgentInvokeOptions(),
        plugins: PluginRegistry? = nil
    ) throws -> AsyncThrowingStream<AgentStreamingChunk, Error> {
        try invokeStreaming(template.render(variables), options: options, plugins: plugins)
    }
}
