package com.cortexswarm.cortexkernel.agents

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ModelInfo
import com.cortexswarm.com.cortexswarm.cortexkernel.core.StreamChunk
import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.isFinal
import com.cortexswarm.cortexkernel.connectors.jsonDecoding
import com.cortexswarm.cortexkernel.connectors.regexDecoding
import com.cortexswarm.cortexkernel.connectors.schemaDecoding
import com.cortexswarm.cortexkernel.connectors.supportsVision
import com.cortexswarm.cortexkernel.connectors.thinkingContent
import com.cortexswarm.cortexkernel.diagnostics.AgentDiagnostics
import com.cortexswarm.cortexkernel.diagnostics.ExecutionTimings
import com.cortexswarm.cortexkernel.history.ChatHistory
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.planning.AutoFunctionCalling
import com.cortexswarm.cortexkernel.planning.ToolCallRecord
import com.cortexswarm.cortexkernel.plugins.PluginRegistry
import com.cortexswarm.cortexkernel.templates.KernelPromptTemplate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion

/**
 * Conversational agent backed by an on-device chat-completion connector.
 *
 * Maintains an internal [ChatHistory] across turns. System [instructions] are
 * injected as the first message on the first invocation.
 *
 * When plugins are registered on the [kernel], each invocation automatically runs
 * the tool-call loop via [AutoFunctionCalling] until the model produces a final
 * text response or [AgentInvokeOptions.maxToolIterations] is reached.
 *
 * Usage:
 * ```kotlin
 * val agent = ChatCompletionAgent(kernel = kernel, instructions = "You are a helpful assistant.")
 * val response = agent.invoke("What is the weather in Mumbai?")
 * println(response.text)
 * response.toolCallLog.forEach { println("Called: ${it.call.name} → ${it.result}") }
 * ```
 *
 * @param kernel       The kernel that supplies the connector and plugin registry.
 * @param name         Human-readable agent name (surfaced in multi-agent scenarios).
 * @param instructions System prompt / persona instructions prepended to every session.
 */
class ChatCompletionAgent(
    val kernel: CortexKernel,
    val name: String = "Agent",
    val instructions: String = "",
) {
    val history = ChatHistory()
    private var cachedModelInfo: ModelInfo? = null

    /** Tool invocations from the most recent [invoke] or [invokeStreaming] call. */
    var lastToolCallLog: List<ToolCallRecord> = emptyList()
        private set

    /**
     * Send [userMessage] to the model and return the assistant reply.
     *
     * On the first call, [instructions] (if non-blank) are inserted as a system message
     * before the user turn. All subsequent turns accumulate in the same internal history,
     * enabling multi-turn conversations.
     *
     * When plugins are registered, [AutoFunctionCalling] drives the completion loop
     * automatically. The returned [AgentResponse.toolCallLog] lists every function
     * that was invoked.
     *
     * **Threading:** This method performs on-device inference synchronously and will block
     * the calling thread until the model returns a response. Always call it on a background
     * dispatcher — never on the main / UI thread:
     * ```kotlin
     * viewModelScope.launch(Dispatchers.IO) {
     *     val response = agent.invoke("Hello")
     * }
     * ```
     *
     * @param userMessage Text from the user.
     * @param options     Per-call inference and tool-calling settings.
     * @param plugins     Optional plugin registry override; falls back to kernel plugins.
     * @return [AgentResponse] containing the final assistant reply and tool-call audit log.
     */
    fun invoke(
        userMessage: String,
        options: AgentInvokeOptions = AgentInvokeOptions(),
        plugins: PluginRegistry? = null,
    ): AgentResponse = invokeImpl(userMessage, options, plugins)

    private fun invokeImpl(
        userMessage: String,
        options: AgentInvokeOptions,
        plugins: PluginRegistry?,
    ): AgentResponse {
        if (history.messages.isEmpty() && instructions.isNotBlank()) {
            history.addSystemMessage(instructions)
        }
        history.addUserMessage(userMessage)

        val connector = kernel.getRequiredService<ChatCompletionConnector>()
        val registry = plugins ?: kernel.plugins
        val startMs = System.currentTimeMillis()
        val modelInfo = resolveModelInfo(connector)

        return if (registry.isEmpty) {
            lastToolCallLog = emptyList()
            val result = connector.runCompletion(history.messages, options.executionSettings)
            history.addAssistantMessage(result.text)
            AgentResponse(
                result = result,
                diagnostics = AgentDiagnostics(
                    usage = result.usage,
                    thinking = result.thinkingContent,
                    timings = ExecutionTimings(
                        totalMs = System.currentTimeMillis() - startMs,
                        iterationCount = 1,
                    ),
                    modelInfo = modelInfo,
                ),
            )
        } else {
            val afc = AutoFunctionCalling(maxIterations = options.maxToolIterations)
            val afcResult = afc.execute(
                history = history,
                connector = connector,
                plugins = registry,
                settings = options.executionSettings,
            )
            history.addAssistantMessage(afcResult.text)
            lastToolCallLog = afcResult.toolCallLog
            AgentResponse(
                result = com.cortexswarm.cortexkernel.connectors.InferenceResult(
                    text = afcResult.text,
                    usage = afcResult.usage,
                    thinkingContent = afcResult.thinkingContent,
                ),
                toolCallLog = afcResult.toolCallLog,
                diagnostics = AgentDiagnostics(
                    usage = afcResult.usage,
                    toolCalls = afcResult.toolCallLog,
                    thinking = afcResult.thinkingContent,
                    timings = ExecutionTimings(
                        totalMs = System.currentTimeMillis() - startMs,
                        iterationCount = afcResult.iterationCount,
                    ),
                    modelInfo = modelInfo,
                ),
            )
        }
    }

    /**
     * Send [userMessage] to the model and stream the assistant reply token by token.
     *
     * The flow emits [StreamChunk]s as they arrive. The last chunk has a non-null
     * [StreamChunk.finishReason]; use the [isFinal] extension property to detect it.
     * The full response text is assembled from deltas and appended to internal history
     * when the flow completes.
     *
     * @param userMessage Text from the user.
     * @param options     Per-call inference and tool-calling settings.
     * @param plugins     Optional plugin registry override.
     * @return [Flow] of [StreamChunk]s.
     */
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
        val streamLog = mutableListOf<ToolCallRecord>()

        val source = if (registry.isEmpty) {
            lastToolCallLog = emptyList()
            connector.runCompletionStreaming(history.messages, options.executionSettings)
        } else {
            val afc = AutoFunctionCalling(maxIterations = options.maxToolIterations)
            afc.executeStreaming(
                history = history,
                connector = connector,
                plugins = registry,
                settings = options.executionSettings,
                outLog = streamLog,
            )
        }

        return buildTrackingFlow(source, assembled)
            .onCompletion {
                lastToolCallLog = streamLog.toList()
                history.addAssistantMessage(assembled.toString())
            }
    }

    /**
     * Render [template] with [variables] and stream the result.
     */
    fun invokeStreaming(
        template: KernelPromptTemplate,
        variables: Map<String, Any> = emptyMap(),
        options: AgentInvokeOptions = AgentInvokeOptions(),
    ): Flow<StreamChunk> = invokeStreaming(template.render(variables), options)

    /**
     * Render [template] with [variables] and send the result as a user message.
     */
    fun invoke(
        template: KernelPromptTemplate,
        variables: Map<String, Any> = emptyMap(),
        options: AgentInvokeOptions = AgentInvokeOptions(),
    ): AgentResponse = invoke(template.render(variables), options)

    /**
     * Send [userMessage] to the model and request a JSON response.
     */
    fun invokeJson(
        userMessage: String,
        options: AgentInvokeOptions = AgentInvokeOptions(),
    ): AgentResponse {
        val settings = options.executionSettings
        settings.constrainedDecoding = jsonDecoding()
        return invoke(userMessage, options.copy(executionSettings = settings))
    }

    /**
     * Send [userMessage] to the model and request a response matching [jsonSchema].
     */
    fun invokeWithSchema(
        userMessage: String,
        jsonSchema: String,
        options: AgentInvokeOptions = AgentInvokeOptions(),
    ): AgentResponse {
        val settings = options.executionSettings
        settings.constrainedDecoding = schemaDecoding(jsonSchema)
        return invoke(userMessage, options.copy(executionSettings = settings))
    }

    /**
     * Send [userMessage] to the model and request a response matching [regexPattern].
     */
    fun invokeWithRegex(
        userMessage: String,
        regexPattern: String,
        options: AgentInvokeOptions = AgentInvokeOptions(),
    ): AgentResponse {
        val settings = options.executionSettings
        settings.constrainedDecoding = regexDecoding(regexPattern)
        return invoke(userMessage, options.copy(executionSettings = settings))
    }

    /**
     * Validates that the current model supports vision if the history contains images.
     *
     * @throws IllegalStateException if images are present but vision is unsupported.
     */
    fun validateCapabilities() {
        val connector = kernel.getRequiredService<ChatCompletionConnector>()
        val modelInfo = resolveModelInfo(connector) ?: return
        
        val hasImages = history.messages.any { msg -> 
            msg.parts.any { it.type == com.cortexswarm.com.cortexswarm.cortexkernel.core.ContentPartType.IMAGE }
        }
        
        if (hasImages && !modelInfo.supportsVision()) {
            throw IllegalStateException("Model '${modelInfo.modelId}' does not support vision, but images were provided in history.")
        }
    }

    /**
     * Resets the agent's conversation history.
     *
     * Clears all accumulated [ChatHistory] messages, including previously injected system
     * instructions. The [instructions] property is retained and will be re-injected on the
     * next [invoke] or [invokeStreaming] call.
     */
    fun reset() {
        history.clear()
        lastToolCallLog = emptyList()
    }

    // ── Private helpers ───────────────────────────────────────────────────

    /**
     * Returns [ModelInfo] for the connector, caching the result after the first call.
     *
     * Some connectors perform a native call to fetch model info; caching avoids
     * repeating this on every turn.
     */
    private fun resolveModelInfo(connector: ChatCompletionConnector): ModelInfo? = try {
        cachedModelInfo ?: connector.fetchModelInfo().also { cachedModelInfo = it }
    } catch (_: Exception) {
        null
    }

    private fun buildTrackingFlow(
        source: Flow<StreamChunk>,
        assembled: StringBuilder,
    ): Flow<StreamChunk> = flow {
        source.collect { chunk ->
            if (chunk.text.isNotEmpty()) assembled.append(chunk.text)
            emit(chunk)
        }
    }
}
