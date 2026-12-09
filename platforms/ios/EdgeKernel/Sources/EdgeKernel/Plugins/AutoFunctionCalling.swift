import Foundation
import EdgeKernelCoreKit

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

    public let filters: [FunctionFilter]

    public init(maxIterations: Int = defaultMaxIterations, filters: [FunctionFilter] = []) {
        self.maxIterations = maxIterations
        self.filters = filters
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

            if result.finishReason != FinishReason.toolCall && result.toolCalls.isEmpty {
                if !result.text.isEmpty {
                    history.addAssistantMessage(result.text)
                }
                return Outcome(text: result.text, usage: totalUsage, toolCallLog: toolLog, iterationCount: iteration + 1, thinkingContent: result.thinkingContent)
            }

            let records = try processToolCalls(
                result.toolCalls,
                content: result.text,
                plugins: plugins,
                history: history
            )
            toolLog.append(contentsOf: records)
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
    ) -> AsyncThrowingStream<StreamingChunk, Error> {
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
                        var iterationAssembled = ""

                        let stream = sendableConnector.connector.runCompletionStreaming(
                            history: history.messages,
                            settings: settingsWithTools
                        )
                        for try await chunk in stream {
                            continuation.yield(chunk)
                            if !chunk.text.isEmpty { iterationAssembled += chunk.text }
                            if let tcChunk = chunk.toolCallChunk {
                                _ = toolAssembler.processChunk(tcChunk)
                            }
                            if let fr = chunk.finishReason {
                                lastFinishReason = fr
                            }
                        }

                        if lastFinishReason != FinishReason.toolCall {
                            if !iterationAssembled.isEmpty {
                                history.addAssistantMessage(iterationAssembled)
                            }
                            continuation.finish()
                            return
                        }

                        try Task.checkCancellation()  // check before plugin execution

                        let toolCalls = toolAssembler.finalizeInference()
                        let records = try processToolCalls(
                            toolCalls,
                            content: iterationAssembled,
                            plugins: plugins,
                            history: history
                        )
                        for record in records {
                            logAccumulator?.append(record)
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

    @discardableResult
    private func processToolCalls(
        _ toolCalls: [ToolCall],
        content: String?,
        plugins: PluginRegistry,
        history: ChatHistory
    ) throws -> [ToolCallRecord] {
        history.addAssistantWithToolCallsMessage(toolCalls, content: content)
        var records: [ToolCallRecord] = []

        for call in toolCalls {
            let functionResult = try invokeWithFilters(call, plugins: plugins)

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

            let record = ToolCallRecord(call: call, result: resultText)
            records.append(record)
            history.addToolResultMessage(
                toolCallId: call.id,
                toolName: call.name,
                result: resultText,
                isError: isError
            )
        }
        return records
    }

    private func invokeWithFilters(_ call: ToolCall, plugins: PluginRegistry) throws -> FunctionResult {
        func runFunction(_ target: ToolCall) throws -> FunctionResult {
            do {
                let (pluginName, functionName) = parseToolName(target.name)
                if let plugin = plugins.getPlugin(named: pluginName),
                   let function = plugin.functions[functionName] {
                    return try function.invoke(arguments: target.arguments)
                } else {
                    return .failure(
                        "Plugin or function not found: '\(target.name)'. " +
                            "Ensure the plugin is registered via KernelBuilder.withPlugin()."
                    )
                }
            } catch {
                return .failure(error.localizedDescription)
            }
        }

        var next: (ToolCall) throws -> FunctionResult = runFunction
        for filter in filters.reversed() {
            let inner = next
            next = { target throws in try filter(target, inner) }
        }
        do {
            return try next(call)
        } catch let cancellation as CancellationError {
            throw cancellation
        } catch {
            return .failure(error.localizedDescription)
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
                        type: .string,
                        description: p.description,
                        required: p.isRequired,
                        enumValues: p.enumValues
                    )
                }
            )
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
