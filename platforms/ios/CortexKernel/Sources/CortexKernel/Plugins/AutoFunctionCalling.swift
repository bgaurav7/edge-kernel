import Foundation

/// Output of ``AutoFunctionCalling/execute(history:connector:plugins:settings:outLog:)``.
public struct AutoFunctionCallingResult: Sendable {
    public let text: String
    public let modelId: String?
    public let iterationCount: Int
    /// Aggregated token counts across all iterations; nil when not reported by the connector.
    public let usage: TokenUsage?
    /// Chain-of-thought content from the final answer turn; nil when absent.
    public let thinkingContent: String?
}

/// Drives the automatic tool-call dispatch loop for ``ChatCompletionAgent``.
public final class AutoFunctionCalling: @unchecked Sendable {
    public static let defaultMaxIterations = 10
    public let maxIterations: Int

    public init(maxIterations: Int = AutoFunctionCalling.defaultMaxIterations) {
        self.maxIterations = maxIterations
    }

    public func execute(
        history: ChatHistory,
        connector: any ChatCompletionConnector,
        plugins: PluginRegistry,
        settings: ExecutionSettings = ExecutionSettings(),
        outLog: inout [ToolCallRecord]
    ) throws -> AutoFunctionCallingResult {
        let toolDefs = buildToolDefinitions(plugins: plugins)
        var settingsWithTools = settings
        settingsWithTools.tools = toolDefs
        outLog = []
        var accumulatedUsage: TokenUsage?

        for iteration in 0..<maxIterations {
            let result = try connector.runCompletion(messages: history.messages, settings: settingsWithTools)
            accumulatedUsage = accumulatedUsage.map { $0 + (result.usage ?? TokenUsage()) } ?? result.usage
            if !result.hasToolCalls {
                return AutoFunctionCallingResult(
                    text: result.text ?? "",
                    modelId: result.modelId,
                    iterationCount: iteration + 1,
                    usage: accumulatedUsage,
                    thinkingContent: result.thinkingContent
                )
            }
            history.addAssistantWithToolCallsMessage(result.toolCalls)
            for call in result.toolCalls {
                let resultText = invoke(call: call, plugins: plugins)
                history.addToolResultMessage(toolCallId: call.id, result: resultText)
                outLog.append(ToolCallRecord(call: call, result: resultText))
            }
        }

        let finalResult = try connector.runCompletion(messages: history.messages, settings: settings)
        accumulatedUsage = accumulatedUsage.map { $0 + (finalResult.usage ?? TokenUsage()) } ?? finalResult.usage
        return AutoFunctionCallingResult(
            text: finalResult.text ?? "Max iterations reached without a final text response.",
            modelId: finalResult.modelId,
            iterationCount: maxIterations,
            usage: accumulatedUsage,
            thinkingContent: finalResult.thinkingContent
        )
    }

    public func executeStreaming(
        history: ChatHistory,
        connector: any ChatCompletionConnector,
        plugins: PluginRegistry,
        settings: ExecutionSettings = ExecutionSettings(),
        logAccumulator: ToolCallLogAccumulator? = nil
    ) -> AsyncThrowingStream<StreamingChunk, Error> {
        let history = history
        let connector = connector
        let plugins = plugins
        let settings = settings
        let logAccumulator = logAccumulator
        let maxIterations = maxIterations

        return AsyncThrowingStream { continuation in
            Task {
                do {
                    var settingsWithTools = settings
                    settingsWithTools.tools = self.buildToolDefinitions(plugins: plugins)
                    logAccumulator?.reset()

                    for _ in 0..<maxIterations {
                        try Task.checkCancellation()
                        let result = try connector.runCompletion(
                            messages: history.messages,
                            settings: settingsWithTools
                        )
                        if !result.hasToolCalls {
                            // Emit the already-obtained result as a synthetic stream.
                            // This avoids a second connector round-trip for text-only turns.
                            let text = result.text ?? ""
                            if !text.isEmpty {
                                continuation.yield(StreamingChunk(textDelta: text))
                            }
                            continuation.yield(StreamingChunk(textDelta: "", isFinal: true, modelId: result.modelId))
                            continuation.finish()
                            return
                        }
                        history.addAssistantWithToolCallsMessage(result.toolCalls)
                        for call in result.toolCalls {
                            try Task.checkCancellation()
                            let resultText = self.invoke(call: call, plugins: plugins)
                            history.addToolResultMessage(toolCallId: call.id, result: resultText)
                            logAccumulator?.append(ToolCallRecord(call: call, result: resultText))
                        }
                    }

                    // Max iterations — strip tool schemas, stream the forced final turn.
                    try Task.checkCancellation()
                    for try await chunk in connector.runCompletionStreaming(
                        messages: history.messages,
                        settings: settings
                    ) {
                        try Task.checkCancellation()
                        continuation.yield(chunk)
                    }
                    continuation.finish()
                } catch {
                    continuation.finish(throwing: error)
                }
            }
        }
    }

    private func invoke(call: ToolCall, plugins: PluginRegistry) -> String {
        let parts = parseToolName(call.name)
        guard let fn = plugins.getFunction(pluginName: parts.plugin, functionName: parts.function) else {
            return "Error: Function '\(call.name)' not found in registry."
        }
        do {
            let result = try fn.invoke(arguments: call.arguments)
            switch result {
            case .success(let value): return value
            case .failure(let message): return "Error: \(message)"
            }
        } catch {
            return "Error: Invocation of '\(call.name)' failed: \(error.localizedDescription)"
        }
    }

    private func buildToolDefinitions(plugins: PluginRegistry) -> [ToolDefinition] {
        plugins.allFunctions.map { meta in
            ToolDefinition(
                name: meta.fullyQualifiedName,
                description: meta.description,
                parameters: meta.parameters.map {
                    ToolParameterSchema(name: $0.name, description: $0.description, isRequired: $0.isRequired)
                }
            )
        }
    }

    private func parseToolName(_ name: String) -> (plugin: String, function: String) {
        if let dot = name.firstIndex(of: ".") {
            let plugin = String(name[..<dot])
            let function = String(name[name.index(after: dot)...])
            return (plugin, function)
        }
        return (name, name)
    }
}
