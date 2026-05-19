package com.cortexswarm.cortexkernel.planning

import com.cortexswarm.cortexkernel.connectors.*
import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.EmbeddingConnector
import com.cortexswarm.cortexkernel.connectors.StreamingListener
import com.cortexswarm.cortexkernel.history.ChatHistory
import com.cortexswarm.cortexkernel.plugins.PluginRegistry
import com.cortexswarm.cortexkernel.plugins.FunctionResult
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow

class AutoFunctionCalling(val maxIterations: Int = DEFAULT_MAX_ITERATIONS) {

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
                return Outcome(result.text, totalUsage, toolLog, iteration + 1, result.metadata["thinking"])
            }

            history.addAssistantWithToolCallsMessage(result.toolCalls)

            for (call in result.toolCalls) {
                val functionResult = try {
                    val (pluginName, functionName) = parseToolName(call.name)
                    plugins.getPlugin(pluginName)?.functions?.get(functionName)?.invoke(call.arguments)
                        ?: FunctionResult.Error("Plugin '$pluginName' not found")
                } catch (e: Exception) {
                    FunctionResult.Error(e.message ?: "Unknown error")
                }

                val resultText = when (functionResult) {
                    is FunctionResult.Success -> functionResult.value
                    is FunctionResult.Error -> "Error: ${functionResult.message}"
                    else -> "Unknown error"
                }

                toolLog += ToolCallRecord(call, resultText)
                history.addToolResultMessage(call.id, call.name, resultText, functionResult is FunctionResult.Error)
            }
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
                return@channelFlow
            }

            ensureActive()  // check cancellation before plugin execution

            val toolCalls = toolAssembler.finalizeInference()
            history.addAssistantWithToolCallsMessage(toolCalls, iterationAssembled.toString())

            for (call in toolCalls) {
                val functionResult = try {
                    val (pluginName, functionName) = parseToolName(call.name)
                    plugins.getPlugin(pluginName)?.functions?.get(functionName)?.invoke(call.arguments)
                        ?: FunctionResult.Error("Plugin '$pluginName' not found")
                } catch (e: Exception) {
                    FunctionResult.Error(e.message ?: "Unknown error")
                }

                val resultText = when (functionResult) {
                    is FunctionResult.Success -> functionResult.value
                    is FunctionResult.Error -> "Error: ${functionResult.message}"
                    else -> "Unknown error"
                }

                val record = ToolCallRecord(call, resultText)
                outLog?.add(record)
                history.addToolResultMessage(call.id, call.name, resultText, functionResult is FunctionResult.Error)
            }
        }
    }

    private fun buildToolDefinitions(plugins: PluginRegistry): List<ToolDefinition> =
        plugins.allFunctions().map { meta ->
            val def = ToolDefinition(
                meta.fullyQualifiedName,
                meta.description,
                meta.parameters.map { p ->
                    ToolParameter(
                        p.name,
                        p.description,
                        ToolParameterType.STRING,
                        p.isRequired,
                        p.enumValues
                    )
                }
            )
            def.returnDescription = meta.returnDescription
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
