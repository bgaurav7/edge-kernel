import Foundation
import CortexKernelCore

public final class ChatCompletionAgent: @unchecked Sendable {
    public let kernel: CortexKernel
    public let name: String
    public let instructions: String
    public let history = ChatHistory()
    
    private let cachedModelInfo = Locked<ModelInfo?>(nil)
    private let lastToolLog = Locked<[ToolCallRecord]>([])

    public var lastToolCallLog: [ToolCallRecord] { lastToolLog.value }

    public init(kernel: CortexKernel, name: String = "Agent", instructions: String = "") {
        self.kernel = kernel
        self.name = name
        self.instructions = instructions
    }

    public func invoke(
        userMessage: String,
        options: AgentInvokeOptions = AgentInvokeOptions(),
        plugins: PluginRegistry? = nil
    ) throws -> AgentResponse {
        if history.messages.isEmpty && !instructions.isEmpty {
            history.addSystemMessage(instructions)
        }
        history.addUserMessage(userMessage)

        let connector: any ChatCompletionConnector = try kernel.getRequiredService(ChatCompletionConnector.self)
        let registry = plugins ?? kernel.plugins
        let start = Date()
        let modelInfo = resolveModelInfo(connector)

        if registry.isEmpty {
            lastToolLog.value = []
            let result = try connector.runCompletion(history: history.messages, settings: options.executionSettings)
            history.addAssistantMessage(result.text)
            let elapsed = Date().timeIntervalSince(start)
            return AgentResponse(
                result: result,
                toolCallLog: [],
                diagnostics: AgentDiagnostics(
                    usage: result.usage,
                    thinking: result.thinkingContent,
                    timings: ExecutionTimings(totalMs: Int64(elapsed * 1000), iterationCount: 1),
                    modelInfo: modelInfo
                )
            )
        }

        let afc = AutoFunctionCalling(maxIterations: options.maxToolIterations)
        let outcome = try afc.execute(
            history: history,
            connector: connector,
            plugins: registry,
            settings: options.executionSettings
        )

        history.addAssistantMessage(outcome.text)
        lastToolLog.value = outcome.toolCallLog
        let elapsed = Date().timeIntervalSince(start)

        var meta: [String: String] = [:]
        if let thinking = outcome.thinkingContent { meta["thinking"] = thinking }
        var finalResult = InferenceResult(
            text: outcome.text,
            finishReason: .stop,
            toolCalls: [],
            metadata: meta
        )
        finalResult.usage = outcome.usage
        return AgentResponse(
            result: finalResult,
            toolCallLog: outcome.toolCallLog,
            diagnostics: AgentDiagnostics(
                usage: outcome.usage,
                toolCalls: outcome.toolCallLog,
                thinking: outcome.thinkingContent,
                timings: ExecutionTimings(totalMs: Int64(elapsed * 1000), iterationCount: outcome.iterationCount),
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
        try invoke(userMessage: template.render(variables), options: options, plugins: plugins)
    }

    public func invokeJson(userMessage: String, options: AgentInvokeOptions = AgentInvokeOptions()) throws -> AgentResponse {
        var settings = options.executionSettings
        settings.toolChoice = nil
        settings.constrainedDecoding = CoreExtensions.jsonDecoding()
        return try invoke(userMessage: userMessage, options: AgentInvokeOptions(executionSettings: settings, maxToolIterations: options.maxToolIterations))
    }

    public func invokeWithSchema(userMessage: String, jsonSchema: String, options: AgentInvokeOptions = AgentInvokeOptions()) throws -> AgentResponse {
        var settings = options.executionSettings
        settings.toolChoice = nil
        settings.constrainedDecoding = CoreExtensions.schemaDecoding(jsonSchema)
        return try invoke(userMessage: userMessage, options: AgentInvokeOptions(executionSettings: settings, maxToolIterations: options.maxToolIterations))
    }

    public func validateCapabilities() throws {
        let connector: any ChatCompletionConnector = try kernel.getRequiredService(ChatCompletionConnector.self)
        guard let modelInfo = resolveModelInfo(connector) else { return }
        
        let hasImages = history.messages.contains { msg in msg.parts.contains { $0.type == .image } }
        if hasImages && !modelInfo.supportsVision() {
            throw NSError(domain: "CortexKernel", code: 1, userInfo: [NSLocalizedDescriptionKey: "Model '\(modelInfo.modelId)' does not support vision."])
        }
        
        let hasAudio = history.messages.contains { msg in msg.parts.contains { $0.type == .audio } }
        if hasAudio && !modelInfo.supportsAudio() {
            throw NSError(domain: "CortexKernel", code: 2, userInfo: [NSLocalizedDescriptionKey: "Model '\(modelInfo.modelId)' does not support audio."])
        }
    }

    public func invokeStreaming(
        userMessage: String,
        options: AgentInvokeOptions = AgentInvokeOptions(),
        plugins: PluginRegistry? = nil
    ) throws -> AsyncThrowingStream<StreamChunk, Error> {
        if history.messages.isEmpty && !instructions.isEmpty {
            history.addSystemMessage(instructions)
        }
        history.addUserMessage(userMessage)

        let connector: any ChatCompletionConnector = try kernel.getRequiredService(ChatCompletionConnector.self)
        let registry = plugins ?? kernel.plugins
        let assembled = Locked("")
        let toolAssembler = ToolCallChunkAssembler()
        let streamLog = ToolCallLogAccumulator()
        let pluginsEnabled = !registry.isEmpty

        let source: AsyncThrowingStream<StreamChunk, Error>
        if pluginsEnabled {
            let afc = AutoFunctionCalling(maxIterations: options.maxToolIterations)
            source = afc.executeStreaming(history: history, connector: connector, plugins: registry, settings: options.executionSettings, logAccumulator: streamLog)
        } else {
            source = try connector.runCompletionStreaming(history: history.messages, settings: options.executionSettings)
        }

        return AsyncThrowingStream { continuation in
            let task = Task {
                do {
                    for try await chunk in source {
                        continuation.yield(chunk)
                        if !chunk.text.isEmpty { assembled.value += chunk.text }
                        if !pluginsEnabled, let tcChunk = chunk.toolCallChunk {
                            _ = toolAssembler.processChunk(tcChunk)
                        }

                        if chunk.finishReason != nil {
                            if pluginsEnabled {
                                if chunk.finishReason == .toolCall {
                                    assembled.value = ""
                                } else if !assembled.value.isEmpty {
                                    history.addAssistantMessage(assembled.value)
                                }
                            } else {
                                let finalToolCalls = toolAssembler.finalizeInference()
                                if !finalToolCalls.isEmpty {
                                    history.addAssistantWithToolCallsMessage(finalToolCalls)
                                } else if !assembled.value.isEmpty {
                                    history.addAssistantMessage(assembled.value)
                                }
                            }
                            lastToolLog.value = streamLog.records
                        }
                    }
                    continuation.finish()
                } catch {
                    continuation.finish(throwing: error)
                }
            }
            // Cancel the inner task when the consumer abandons the stream so
            // native inference stops and does not run unobserved.
            continuation.onTermination = { @Sendable _ in task.cancel() }
        }
    }

    public func reset() {
        history.clear()
        lastToolLog.value = []
    }

    private func resolveModelInfo(_ connector: any ChatCompletionConnector) -> ModelInfo? {
        if let cached = cachedModelInfo.value { return cached }
        let info = try? connector.fetchModelInfo()
        cachedModelInfo.value = info
        return info
    }
}

private final class Locked<T>: @unchecked Sendable {
    private let lock = NSLock()
    private var _value: T
    init(_ value: T) { self._value = value }
    var value: T {
        get { lock.withLock { _value } }
        set { lock.withLock { _value = newValue } }
    }
}

extension NSLock {
    func withLock<T>(_ body: () -> T) -> T {
        lock()
        defer { unlock() }
        return body()
    }
}
