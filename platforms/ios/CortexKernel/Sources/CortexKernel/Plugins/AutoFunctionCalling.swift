import Foundation
import CortexKernelCore

public final class AutoFunctionCalling: @unchecked Sendable {
    public static let defaultMaxIterations = 10
    public let maxIterations: Int

    public struct Outcome {
        public let text: String
        public let usage: TokenUsage?
        public let toolCallLog: [ToolCallRecord]
        public let iterationCount: Int
        public let thinkingContent: String?
    }

    public init(maxIterations: Int = defaultMaxIterations) {
        self.maxIterations = maxIterations
    }

    public func execute(
        history: ChatHistory,
        connector: any ChatCompletionConnector,
        plugins: PluginRegistry,
        settings: ExecutionSettings
    ) throws -> Outcome {
        var totalUsage: TokenUsage?
        var toolLog: [ToolCallRecord] = []
        let settingsWithTools = copySettingsWithTools(settings, tools: buildToolDefinitions(plugins: plugins))

        for iteration in 0..<maxIterations {
            let result = connector.runCompletion(history: history.messages, settings: settingsWithTools)
            
            if let iterationUsage = result.usage {
                totalUsage = totalUsage == nil ? iterationUsage : totalUsage! + iterationUsage
            }

            if result.finishReason != .toolCall && result.toolCalls.isEmpty {
                return Outcome(text: result.text, usage: totalUsage, toolCallLog: toolLog, iterationCount: iteration + 1, thinkingContent: result.thinkingContent)
            }

            history.addAssistantWithToolCallsMessage(result.toolCalls)

            for call in result.toolCalls {
                let functionResult: FunctionResult
                do {
                    let (pluginName, functionName) = parseToolName(call.name)
                    if let plugin = plugins.getPlugin(named: pluginName), let function = plugin.functions[functionName] {
                        functionResult = try function.invoke(arguments: call.arguments)
                    } else {
                        functionResult = .failure("Plugin '\(pluginName)' not found")
                    }
                } catch {
                    functionResult = .failure(error.localizedDescription)
                }

                let resultText: String
                var isError = false
                switch functionResult {
                case .success(let value): resultText = value
                case .failure(let message):
                    resultText = "Error: \(message)"
                    isError = true
                }

                toolLog.append(ToolCallRecord(call: call, result: resultText))
                history.addToolResultMessage(toolCallId: call.id, toolName: call.name, result: resultText, isError: isError)
            }
        }

        return Outcome(
            text: "Maximum tool iterations (\(maxIterations)) reached. " +
                "Increase AgentInvokeOptions.maxToolIterations or simplify the tool loop.",
            usage: totalUsage,
            toolCallLog: toolLog,
            iterationCount: maxIterations,
            thinkingContent: nil
        )
    }

    public func executeStreaming(
        history: ChatHistory,
        connector: any ChatCompletionConnector,
        plugins: PluginRegistry,
        settings: ExecutionSettings,
        logAccumulator: ToolCallLogAccumulator? = nil
    ) -> AsyncThrowingStream<StreamChunk, Error> {
        let settingsWithTools = copySettingsWithTools(
            settings,
            tools: buildToolDefinitions(plugins: plugins)
        )
        let sendableConnector = SendableChatConnector(connector)
        return AsyncThrowingStream { continuation in
            let task = Task {
                do {
                    for _ in 0..<maxIterations {
                        try Task.checkCancellation()  // check before each model round-trip

                        let toolAssembler = ToolCallChunkAssembler()
                        var lastFinishReason: FinishReason?

                        let stream = sendableConnector.connector.runCompletionStreaming(
                            history: history.messages,
                            settings: settingsWithTools
                        )
                        for try await chunk in stream {
                            continuation.yield(chunk)
                            if let tcChunk = chunk.toolCallChunk {
                                _ = toolAssembler.processChunk(tcChunk)
                            }
                            if let fr = chunk.finishReason {
                                lastFinishReason = fr
                            }
                        }

                        if lastFinishReason != .toolCall {
                            continuation.finish()
                            return
                        }

                        try Task.checkCancellation()  // check before plugin execution

                        let toolCalls = toolAssembler.finalizeInference()
                        try processToolCalls(
                            toolCalls,
                            plugins: plugins,
                            history: history,
                            logAccumulator: logAccumulator
                        )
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

    private func processToolCalls(
        _ toolCalls: [ToolCall],
        plugins: PluginRegistry,
        history: ChatHistory,
        logAccumulator: ToolCallLogAccumulator?
    ) throws {
        history.addAssistantWithToolCallsMessage(toolCalls)

        for call in toolCalls {
            let functionResult: FunctionResult
            do {
                let (pluginName, functionName) = parseToolName(call.name)
                if let plugin = plugins.getPlugin(named: pluginName),
                   let function = plugin.functions[functionName] {
                    functionResult = try function.invoke(arguments: call.arguments)
                } else {
                    functionResult = .failure("Plugin '\(pluginName)' not found")
                }
            } catch {
                functionResult = .failure(error.localizedDescription)
            }

            let resultText: String
            let isError: Bool
            switch functionResult {
            case .success(let value):
                resultText = value
                isError = false
            case .failure(let message):
                resultText = "Error: \(message)"
                isError = true
            }

            logAccumulator?.append(ToolCallRecord(call: call, result: resultText))
            history.addToolResultMessage(
                toolCallId: call.id,
                toolName: call.name,
                result: resultText,
                isError: isError
            )
        }
    }

    private func buildToolDefinitions(plugins: PluginRegistry) -> [ToolDefinition] {
        plugins.allFunctions.map { meta in
            var def = ToolDefinition(
                name: meta.fullyQualifiedName,
                description: meta.description,
                parameters: meta.parameters.map { p in
                    ToolParameter(
                        name: p.name,
                        description: p.description,
                        type: .string,
                        required: p.isRequired,
                        enumValues: p.enumValues
                    )
                }
            )
            def.returnDescription = meta.returnDescription
            return def
        }
    }

    private func copySettingsWithTools(_ settings: ExecutionSettings, tools: [ToolDefinition]) -> ExecutionSettings {
        var copy = ExecutionSettings(
            temperature: settings.temperature,
            maxTokens: settings.maxTokens,
            topP: settings.topP,
            stopSequences: settings.stopSequences,
            candidateCount: settings.candidateCount,
            tools: tools,
            enableThinking: settings.enableThinking
        )
        copy.toolChoice = settings.toolChoice
        copy.constrainedDecoding = settings.constrainedDecoding
        return copy
    }

    private func parseToolName(_ name: String) -> (plugin: String, function: String) {
        let components = name.split(separator: ".", maxSplits: 1)
        if components.count == 2 {
            return (String(components[0]), String(components[1]))
        } else {
            return (name, name)
        }
    }
}
