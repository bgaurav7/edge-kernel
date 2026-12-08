package io.github.bgaurav7.edgekernel.planning

import io.github.bgaurav7.edgekernel.connectors.*
import io.github.bgaurav7.edgekernel.connectors.ChatCompletionConnector
import io.github.bgaurav7.edgekernel.connectors.EmbeddingConnector
import io.github.bgaurav7.edgekernel.connectors.StreamingListener
import io.github.bgaurav7.edgekernel.history.ChatHistory
import io.github.bgaurav7.edgekernel.plugins.PluginRegistry
import io.github.bgaurav7.edgekernel.plugins.FunctionFilter
import io.github.bgaurav7.edgekernel.plugins.FunctionResult
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow

class AutoFunctionCalling(
    val maxIterations: Int = DEFAULT_MAX_ITERATIONS,
    val filters: List<FunctionFilter> = emptyList(),
) {

    data class Outcome(
        val text: String,
        val usage: TokenUsage? = null,
        val toolCallLog: List<ToolCallRecord> = emptyList(),
        val iterationCount: Int = 0,
        val thinkingContent: String? = null,
    )

    fun execute(
        history: ChatHistory,
        connector: ChatCompletionConnector,
        plugins: PluginRegistry,
        settings: ExecutionSettings,
    ): Outcome {
        var totalUsage: TokenUsage? = null
        val toolLog = mutableListOf<ToolCallRecord>()
        val settingsWithTools = copySettingsWithTools(settings, buildToolDefinitions(plugins))

        for (iteration in 0 until maxIterations) {
            val result = connector.runCompletion(history.messages, settingsWithTools)
            
            val iterationUsage = result.usage
            if (iterationUsage != null) {
                totalUsage = if (totalUsage == null) {
                    iterationUsage
                } else {
                    TokenUsage(
                        totalUsage.promptTokens + iterationUsage.promptTokens,
                        totalUsage.completionTokens + iterationUsage.completionTokens,
                        totalUsage.totalTokens + iterationUsage.totalTokens
                    )
                }
            }

            if (result.finishReason != FinishReason.TOOL_CALL && result.toolCalls.isEmpty()) {
                if (result.text.isNotEmpty()) {
                    history.addAssistantMessage(result.text)
                }
                return Outcome(
                    result.text,
                    totalUsage,
                    toolLog,
                    iteration + 1,
                    result.metadata[MetadataKeys.THINKING],
                )
            }

            val records = processToolCalls(
                result.toolCalls,
                result.text,
                history,
                plugins
            )
            toolLog.addAll(records)
        }

        return Outcome(
            "Maximum tool iterations ($maxIterations) reached. " +
                "Increase AgentInvokeOptions.maxToolIterations or simplify the tool loop.",
            totalUsage,
            toolLog,
            maxIterations,
        )
    }

    fun executeStreaming(
        history: ChatHistory,
        connector: ChatCompletionConnector,
        plugins: PluginRegistry,
        settings: ExecutionSettings,
        outLog: MutableList<ToolCallRecord>? = null,
    ): Flow<StreamChunk> = channelFlow {
        val toolDefinitions = buildToolDefinitions(plugins)
        val settingsWithTools = copySettingsWithTools(settings, toolDefinitions)

        for (iteration in 0 until maxIterations) {
            ensureActive()  // check cancellation before each model round-trip

            val toolAssembler = ToolCallChunkAssembler()
            var lastFinishReason: FinishReason? = null
            val iterationAssembled = StringBuilder()

            connector.runCompletionStreamingFlow(history.messages, settingsWithTools).collect { chunk ->
                if (chunk.text.isNotEmpty()) iterationAssembled.append(chunk.text)
                send(chunk)
                chunk.toolCallChunk?.let { toolAssembler.processChunk(it) }
                if (chunk.finishReason != null) lastFinishReason = chunk.finishReason
            }

            if (lastFinishReason != FinishReason.TOOL_CALL) {
                if (iterationAssembled.isNotEmpty()) {
                    history.addAssistantMessage(iterationAssembled.toString())
                }
                return@channelFlow
            }

            ensureActive()  // check cancellation before plugin execution

            val toolCalls = toolAssembler.finalizeInference()
            val records = processToolCalls(
                toolCalls,
                iterationAssembled.toString(),
                history,
                plugins
            )
            outLog?.addAll(records)
        }
    }

    private fun processToolCalls(
        toolCalls: List<ToolCall>,
        content: String,
        history: ChatHistory,
        plugins: PluginRegistry,
    ): List<ToolCallRecord> {
        val records = mutableListOf<ToolCallRecord>()
        history.addAssistantWithToolCallsMessage(toolCalls, content)

        for (call in toolCalls) {
            val functionResult = invokeWithFilters(call, plugins)

            val resultText = when (functionResult) {
                is FunctionResult.Success -> functionResult.value
                is FunctionResult.Error -> "Error: ${functionResult.message}"
                else -> "Unknown error"
            }

            records += ToolCallRecord(call, resultText)
            history.addToolResultMessage(call.id, call.name, resultText, functionResult is FunctionResult.Error)
        }
        return records
    }

    private fun invokeWithFilters(call: ToolCall, plugins: PluginRegistry): FunctionResult {
        fun runFunction(target: ToolCall): FunctionResult = try {
            val (pluginName, functionName) = parseToolName(target.name)
            plugins.getPlugin(pluginName)?.functions?.get(functionName)?.invoke(target.arguments)
                ?: FunctionResult.Error(
                    "Plugin or function not found: '${target.name}'. " +
                        "Ensure the plugin is registered with KernelBuilder.withPlugin()."
                )
        } catch (e: Exception) {
            FunctionResult.Error(e.message ?: "Unknown error")
        }

        var next: (ToolCall) -> FunctionResult = ::runFunction
        for (filter in filters.reversed()) {
            val inner = next
            next = { target -> filter.invoke(target, inner) }
        }
        return try {
            // A copy: ToolCall is mutable, and history must keep what the model asked for.
            next(ToolCall(call.id, call.name, call.arguments.toMap()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FunctionResult.Error(e.message ?: "Unknown error")
        }
    }

    private fun buildToolDefinitions(plugins: PluginRegistry): List<ToolDefinition> =
        plugins.allFunctions().map { meta ->
            val def = ToolDefinition(
                meta.fullyQualifiedName,
                meta.description,
                meta.parameters.map { p ->
                    ToolParameter(p.name, ToolParameterType.STRING, p.description).apply {
                        required = p.isRequired
                        enumValues = p.enumValues
                    }
                }
            )
            def
        }

    private fun copySettingsWithTools(
        settings: ExecutionSettings,
        tools: List<ToolDefinition>,
    ): ExecutionSettings {
        val copy = ExecutionSettings(
            settings.temperature,
            settings.maxTokens,
            settings.topP,
            settings.stopSequences,
            settings.candidateCount,
            tools
        )
        copy.toolChoice = settings.toolChoice
        copy.constrainedDecoding = settings.constrainedDecoding
        copy.enableThinking = settings.enableThinking
        return copy
    }

    private fun parseToolName(name: String): Pair<String, String> {
        val dot = name.indexOf('.')
        return if (dot > 0) {
            name.substring(0, dot) to name.substring(dot + 1)
        } else {
            name to name
        }
    }

    companion object {
        const val DEFAULT_MAX_ITERATIONS = 10
    }
}
