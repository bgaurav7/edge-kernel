@preconcurrency import CortexKernelCore
import Foundation

/// Output of `AutoFunctionCalling.execute(...)`.
public struct AutoFunctionCallingResult: @unchecked Sendable {
    public let text: String
    public let modelId: String?
    public let iterationCount: Int
    /// Aggregated token counts across all iterations; nil when not reported.
    public let usage: TokenUsage?
    /// Chain-of-thought content from `InferenceResult.metadata["thinking"]`; nil when absent.
    public let thinkingContent: String?
}

/// Drives the automatic tool-call dispatch loop for `ChatCompletionAgent`.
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
        settings: ExecutionSettings = defaultExecutionSettings(),
        outLog: inout [ToolCallRecord]
    ) throws -> AutoFunctionCallingResult {
        let toolDefs = buildToolDefinitions(plugins: plugins)
        var settingsWithTools = settings
        settingsWithTools.tools = toolDefs
        outLog = []
        var accumulatedUsage: TokenUsage?
        var modelId: String?

        for iteration in 0..<maxIterations {
            let result = try connector.runCompletion(messages: history.messages, settings: settingsWithTools)
            accumulatedUsage = accumulate(accumulatedUsage, result.usage)
            if modelId == nil { modelId = connector.fetchModelInfo().modelId }

            if !result.hasToolCalls {
                return AutoFunctionCallingResult(
                    text: result.text,
                    modelId: modelId,
                    iterationCount: iteration + 1,
                    usage: accumulatedUsage,
                    thinkingContent: result.thinkingContent
                )
            }

            history.addAssistantWithToolCallsMessage(result.toolCalls)
            for call in result.toolCalls {
                let resultText = invoke(call: call, plugins: plugins)
                history.addToolResultMessage(toolCallId: call.id, toolName: call.name, result: resultText, isError: resultText.hasPrefix("Error:"))
                outLog.append(ToolCallRecord(call: call, result: resultText))
            }
        }

        let finalResult = try connector.runCompletion(messages: history.messages, settings: settings)
        accumulatedUsage = accumulate(accumulatedUsage, finalResult.usage)
        return AutoFunctionCallingResult(
            text: finalResult.text.isEmpty
                ? "Max iterations reached without a final text response."
                : finalResult.text,
            modelId: modelId,
            iterationCount: maxIterations,
            usage: accumulatedUsage,
            thinkingContent: finalResult.thinkingContent
        )
    }

    public func executeStreaming(
        history: ChatHistory,
        connector: any ChatCompletionConnector,
        plugins: PluginRegistry,
        settings: ExecutionSettings = defaultExecutionSettings(),
        logAccumulator: ToolCallLogAccumulator? = nil
    ) -> AsyncThrowingStream<StreamChunk, Error> {
        AsyncThrowingStream { continuation in
            Task {
                do {
                    var settingsWithTools = settings
                    settingsWithTools.tools = buildToolDefinitions(plugins: plugins)
                    logAccumulator?.reset()
                    var index: Int32 = 0

                    for _ in 0..<maxIterations {
                        try Task.checkCancellation()
                        let result = try connector.runCompletion(
                            messages: history.messages,
                            settings: settingsWithTools
                        )
                        if !result.hasToolCalls {
                            if !result.text.isEmpty {
                                continuation.yield(
                                    StreamChunk(text: result.text, index: index, metadata: [:])
                                )
                                index += 1
                            }
                            continuation.yield(
                                StreamChunk(text: "", index: index, finishReason: result.finishReason, metadata: [:])
                            )
                            continuation.finish()
                            return
                        }
                        history.addAssistantWithToolCallsMessage(result.toolCalls)
                        for call in result.toolCalls {
                            try Task.checkCancellation()
                            let resultText = invoke(call: call, plugins: plugins)
                            history.addToolResultMessage(toolCallId: call.id, toolName: call.name, result: resultText, isError: resultText.hasPrefix("Error:"))
                            logAccumulator?.append(ToolCallRecord(call: call, result: resultText))
                        }
                    }

                    // Max iterations — strip tool schemas, stream the forced final turn.
                    try Task.checkCancellation()
                    for try await chunk in connector.runCompletionStreaming(messages: history.messages, settings: settings) {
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

    // MARK: - Private helpers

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
                parameters: meta.parameters.map { p in
                    ToolParameter(
                        name: p.name,
                        description: p.description,
                        type: .string,
                        required: p.isRequired,
                        enumValues: []
                    )
                }
            )
        }
    }

    private func parseToolName(_ name: String) -> (plugin: String, function: String) {
        if let dot = name.firstIndex(of: ".") {
            return (String(name[..<dot]), String(name[name.index(after: dot)...]))
        }
        return (name, name)
    }

    private func accumulate(_ existing: TokenUsage?, _ new: TokenUsage?) -> TokenUsage? {
        switch (existing, new) {
        case (.none, let n): return n
        case (let e?, .none): return e
        case (let e?, let n?): return e + n
        }
    }
}
