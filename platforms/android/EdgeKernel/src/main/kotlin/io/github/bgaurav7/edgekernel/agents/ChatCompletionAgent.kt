package io.github.bgaurav7.edgekernel.agents

import io.github.bgaurav7.edgekernel.connectors.*
import io.github.bgaurav7.edgekernel.diagnostics.AgentDiagnostics
import io.github.bgaurav7.edgekernel.diagnostics.ExecutionTimings
import io.github.bgaurav7.edgekernel.history.ChatHistory
import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.planning.AutoFunctionCalling
import io.github.bgaurav7.edgekernel.planning.ToolCallChunkAssembler
import io.github.bgaurav7.edgekernel.planning.ToolCallRecord
import io.github.bgaurav7.edgekernel.plugins.PluginRegistry
import io.github.bgaurav7.edgekernel.templates.KernelPromptTemplate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach

class ChatCompletionAgent(
    val kernel: Kernel,
    val name: String = "Agent",
    val instructions: String = "",
    val history: ChatHistory = ChatHistory(),
) {
    private var cachedModelInfo: ModelInfo? = null

    var lastToolCallLog: List<ToolCallRecord> = emptyList()
        private set

    fun invoke(
        userMessage: String,
        options: AgentInvokeOptions = AgentInvokeOptions(),
        plugins: PluginRegistry? = null,
    ): AgentResponse {
        var next: (InvokeContext) -> AgentResponse = { ctx -> runInvoke(ctx.prompt, ctx.options, plugins) }
        for (filter in kernel.invokeFilters.reversed()) {
            val inner = next
            next = { ctx ->
                var called = false
                filter.invoke(ctx) { passed ->
                    check(!called) { "InvokeFilter next() must be called at most once per invoke." }
                    called = true
                    inner(passed)
                }
            }
        }
        return next(InvokeContext(userMessage, options))
    }

    private fun runInvoke(
        userMessage: String,
        options: AgentInvokeOptions,
        plugins: PluginRegistry?,
    ): AgentResponse {
        history.ensureSystemMessage(instructions)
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

        val afc = AutoFunctionCalling(
            maxIterations = options.maxToolIterations,
            filters = kernel.functionFilters,
        )
        val outcome = afc.execute(
            history = history,
            connector = connector,
            plugins = registry,
            settings = options.executionSettings,
        )

        lastToolLog(outcome.toolCallLog)
        val elapsed = System.currentTimeMillis() - start

        val meta = mutableMapOf<String, String>()
        if (outcome.thinkingContent != null) {
            meta[MetadataKeys.THINKING] = outcome.thinkingContent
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
        // Invoke filters cannot see a stream, so a kernel that has them refuses to stream rather than skip them.
        check(kernel.invokeFilters.isEmpty()) { "Streaming is not filtered: use invoke() on a kernel with invoke filters." }
        history.ensureSystemMessage(instructions)
        history.addUserMessage(userMessage)

        val connector = kernel.getRequiredService<ChatCompletionConnector>()
        val registry = plugins ?: kernel.plugins
        val assembled = StringBuilder()
        val toolAssembler = ToolCallChunkAssembler()
        val streamLog = mutableListOf<ToolCallRecord>()
        val pluginsEnabled = !registry.isEmpty

        val source = if (pluginsEnabled) {
            val afc = AutoFunctionCalling(
                maxIterations = options.maxToolIterations,
                filters = kernel.functionFilters,
            )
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
                    // History handled by AutoFunctionCalling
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
