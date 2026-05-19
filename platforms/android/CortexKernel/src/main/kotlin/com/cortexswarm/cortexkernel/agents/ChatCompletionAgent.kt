package com.cortexswarm.cortexkernel.agents

import com.cortexswarm.cortexkernel.connectors.*
import com.cortexswarm.cortexkernel.diagnostics.AgentDiagnostics
import com.cortexswarm.cortexkernel.diagnostics.ExecutionTimings
import com.cortexswarm.cortexkernel.history.ChatHistory
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.planning.AutoFunctionCalling
import com.cortexswarm.cortexkernel.planning.ToolCallChunkAssembler
import com.cortexswarm.cortexkernel.planning.ToolCallRecord
import com.cortexswarm.cortexkernel.plugins.PluginRegistry
import com.cortexswarm.cortexkernel.templates.KernelPromptTemplate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach

class ChatCompletionAgent(
    val kernel: CortexKernel,
    val name: String = "Agent",
    val instructions: String = "",
) {
    val history = ChatHistory()
    private var cachedModelInfo: ModelInfo? = null

    var lastToolCallLog: List<ToolCallRecord> = emptyList()
        private set

    fun invoke(
        userMessage: String,
        options: AgentInvokeOptions = AgentInvokeOptions(),
        plugins: PluginRegistry? = null,
    ): AgentResponse {
        if (history.messages.isEmpty() && instructions.isNotBlank()) {
            history.addSystemMessage(instructions)
        }
        history.addUserMessage(userMessage)

        val connector = kernel.getRequiredService<ChatCompletionConnector>()
        val registry = plugins ?: kernel.plugins
        val start = System.currentTimeMillis()
        val modelInfo = resolveModelInfo(connector)

        if (registry.isEmpty) {
            lastToolLog(emptyList())
            val result = connector.runCompletion(history.messages, options.executionSettings)
            history.addAssistantMessage(result.text)
            val elapsed = System.currentTimeMillis() - start
            return AgentResponse(
                result = result,
                toolCallLog = emptyList(),
                diagnostics = AgentDiagnostics(
                    usage = result.usage,
                    thinking = result.thinkingContent,
                    timings = ExecutionTimings(elapsed, 1),
                    modelInfo = modelInfo,
                ),
            )
        }

        val afc = AutoFunctionCalling(maxIterations = options.maxToolIterations)
        val outcome = afc.execute(
            history = history,
            connector = connector,
            plugins = registry,
            settings = options.executionSettings,
        )

        history.addAssistantMessage(outcome.text)
        lastToolLog(outcome.toolCallLog)
        val elapsed = System.currentTimeMillis() - start

        val meta = mutableMapOf<String, String>()
        if (outcome.thinkingContent != null) {
            meta["thinking"] = outcome.thinkingContent
        }
        val finalResult = InferenceResult(outcome.text, FinishReason.STOP, emptyList(), meta)
        finalResult.usage = outcome.usage

        return AgentResponse(
            result = finalResult,
            toolCallLog = outcome.toolCallLog,
            diagnostics = AgentDiagnostics(
                usage = outcome.usage,
                toolCalls = outcome.toolCallLog,
                thinking = outcome.thinkingContent,
                timings = ExecutionTimings(elapsed, outcome.iterationCount),
                modelInfo = modelInfo,
            ),
        )
    }

    fun invoke(
        template: KernelPromptTemplate,
        variables: Map<String, Any> = emptyMap(),
        options: AgentInvokeOptions = AgentInvokeOptions(),
        plugins: PluginRegistry? = null,
    ): AgentResponse = invoke(template.render(variables), options, plugins)

    fun invokeJson(userMessage: String, options: AgentInvokeOptions = AgentInvokeOptions()): AgentResponse {
        val settings = options.executionSettings.copy()
        settings.toolChoice = null
        settings.constrainedDecoding = jsonDecoding()
        return invoke(userMessage, options.copy(executionSettings = settings))
    }

    fun invokeWithSchema(userMessage: String, jsonSchema: String, options: AgentInvokeOptions = AgentInvokeOptions()): AgentResponse {
        val settings = options.executionSettings.copy()
        settings.toolChoice = null
        settings.constrainedDecoding = schemaDecoding(jsonSchema)
        return invoke(userMessage, options.copy(executionSettings = settings))
    }

    fun validateCapabilities() {
        val connector = kernel.getRequiredService<ChatCompletionConnector>()
        val modelInfo = resolveModelInfo(connector) ?: return
        val hasImages = history.messages.any { msg -> msg.parts.any { it.type == ContentPartType.IMAGE } }
        if (hasImages && !modelInfo.supportsVision()) throw IllegalStateException("Model '${modelInfo.modelId}' does not support vision.")
        val hasAudio = history.messages.any { msg -> msg.parts.any { it.type == ContentPartType.AUDIO } }
        if (hasAudio && !modelInfo.supportsAudio()) throw IllegalStateException("Model '${modelInfo.modelId}' does not support audio.")
    }

    fun invokeStreaming(
        userMessage: String,
        options: AgentInvokeOptions = AgentInvokeOptions(),
        plugins: PluginRegistry? = null,
    ): Flow<StreamChunk> {
        if (history.messages.isEmpty() && instructions.isNotBlank()) {
            history.addSystemMessage(instructions)
        }
        history.addUserMessage(userMessage)

        val connector = kernel.getRequiredService<ChatCompletionConnector>()
        val registry = plugins ?: kernel.plugins
        val assembled = StringBuilder()
        val toolAssembler = ToolCallChunkAssembler()
        val streamLog = mutableListOf<ToolCallRecord>()
        val pluginsEnabled = !registry.isEmpty

        val source = if (pluginsEnabled) {
            val afc = AutoFunctionCalling(maxIterations = options.maxToolIterations)
            afc.executeStreaming(history = history, connector = connector, plugins = registry, settings = options.executionSettings, outLog = streamLog)
        } else {
            connector.runCompletionStreamingFlow(history.messages, options.executionSettings)
        }

        return source.onEach { chunk ->
            if (chunk.text.isNotEmpty()) assembled.append(chunk.text)
            if (!pluginsEnabled) {
                chunk.toolCallChunk?.let { toolAssembler.processChunk(it) }
            }

            if (chunk.finishReason != null) {
                if (pluginsEnabled) {
                    if (chunk.finishReason == FinishReason.TOOL_CALL) {
                        assembled.setLength(0)
                    } else if (assembled.isNotEmpty()) {
                        history.addAssistantMessage(assembled.toString())
                    }
                } else {
                    val finalToolCalls = toolAssembler.finalizeInference()
                    if (finalToolCalls.isNotEmpty()) {
                        history.addAssistantWithToolCallsMessage(finalToolCalls)
                    } else if (assembled.isNotEmpty()) {
                        history.addAssistantMessage(assembled.toString())
                    }
                }
                lastToolLog(streamLog.toList())
            }
        }
    }

    fun reset() {
        history.clear()
        lastToolCallLog = emptyList()
    }

    private fun lastToolLog(log: List<ToolCallRecord>) {
        lastToolCallLog = log
    }

    /** Idiomatic alias for [invokeStreaming]. */
    fun invokeStreamingFlow(
        userMessage: String,
        options: AgentInvokeOptions = AgentInvokeOptions(),
        plugins: PluginRegistry? = null,
    ): Flow<StreamChunk> = invokeStreaming(userMessage, options, plugins)

    private fun resolveModelInfo(connector: ChatCompletionConnector): ModelInfo? {
        if (cachedModelInfo != null) return cachedModelInfo
        val info = connector.fetchModelInfo()
        cachedModelInfo = info
        return info
    }
}

private fun ExecutionSettings.copy(): ExecutionSettings =
    ExecutionSettings(
        temperature,
        maxTokens,
        topP,
        stopSequences,
        candidateCount,
        tools,
    ).also { copy ->
        copy.toolChoice = toolChoice
        copy.constrainedDecoding = constrainedDecoding
        copy.enableThinking = enableThinking
    }
