@preconcurrency import CortexKernelCore
import Foundation

/// Conversational agent backed by an on-device chat-completion connector.
public final class ChatCompletionAgent: @unchecked Sendable {
    public let kernel: CortexKernel
    public let name: String
    public let instructions: String

    private let history = ChatHistory()
    private var cachedModelInfo: ModelInfo?

    /// Tool invocations from the most recent `invoke` or `invokeStreaming` call.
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

    // MARK: - Blocking invoke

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
        let modelInfo = resolveModelInfo(connector: connector)

        if registry.isEmpty {
            lastToolCallLog = []
            let result = try connector.runCompletion(messages: history.messages, settings: options.executionSettings)
            history.addAssistantMessage(result.text)
            let elapsed = Int64(Date().timeIntervalSince1970 * 1000) - startMs
            return AgentResponse(
                result: result,
                diagnostics: AgentDiagnostics(
                    usage: result.usage,
                    thinking: result.thinkingContent,
                    timings: ExecutionTimings(totalMs: elapsed, iterationCount: 1),
                    modelInfo: modelInfo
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

        let finalResult = makeInferenceResult(
            text: outcome.text,
            usage: outcome.usage,
            thinkingContent: outcome.thinkingContent
        )
        return AgentResponse(
            result: finalResult,
            toolCallLog: log,
            diagnostics: AgentDiagnostics(
                usage: outcome.usage,
                toolCalls: log,
                thinking: outcome.thinkingContent,
                timings: ExecutionTimings(totalMs: elapsed, iterationCount: outcome.iterationCount),
                modelInfo: modelInfo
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

    // MARK: - Streaming invoke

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
        let modelId = resolveModelInfo(connector: connector)?.modelId

        return AsyncThrowingStream { continuation in
            Task {
                var assembled = ""
                let logAccumulator = ToolCallLogAccumulator()
                do {
                    let chunkStream: AsyncThrowingStream<StreamChunk, Error>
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
                        assembled += chunk.text
                        continuation.yield(
                            AgentStreamingChunk(
                                textDelta: chunk.text,
                                isFinal: chunk.isFinal,
                                modelId: chunk.isFinal ? modelId : nil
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

    public func invokeStreaming(
        template: KernelPromptTemplate,
        variables: [String: Any] = [:],
        options: AgentInvokeOptions = AgentInvokeOptions(),
        plugins: PluginRegistry? = nil
    ) throws -> AsyncThrowingStream<AgentStreamingChunk, Error> {
        try invokeStreaming(template.render(variables), options: options, plugins: plugins)
    }

    // MARK: - Reset

    /// Clears accumulated conversation history. Instructions are retained and
    /// re-injected on the next `invoke` call.
    public func reset() {
        history.clear()
        lastToolCallLog = []
    }

    // MARK: - Private helpers

    private func resolveModelInfo(connector: any ChatCompletionConnector) -> ModelInfo? {
        if let cached = cachedModelInfo { return cached }
        let info = connector.fetchModelInfo()
        cachedModelInfo = info
        return info
    }
}
