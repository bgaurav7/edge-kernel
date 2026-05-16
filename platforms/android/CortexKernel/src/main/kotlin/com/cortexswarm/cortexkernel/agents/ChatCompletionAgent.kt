package com.cortexswarm.cortexkernel.agents

import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.StreamingChunk
import com.cortexswarm.cortexkernel.diagnostics.AgentDiagnostics
import com.cortexswarm.cortexkernel.diagnostics.ExecutionTimings
import com.cortexswarm.cortexkernel.diagnostics.TokenUsage
import com.cortexswarm.cortexkernel.history.ChatHistory
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.planning.AutoFunctionCalling
import com.cortexswarm.cortexkernel.planning.ToolCallRecord
import com.cortexswarm.cortexkernel.plugins.PluginRegistry
import com.cortexswarm.cortexkernel.templates.KernelPromptTemplate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.withContext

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
    private val history = ChatHistory()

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

        return if (registry.isEmpty) {
            lastToolCallLog = emptyList()
            val result = connector.runCompletion(history.messages, options.executionSettings)
            val text = result.text ?: ""
            history.addAssistantMessage(text)
            AgentResponse(
                text = text,
                modelId = result.modelId,
                diagnostics = AgentDiagnostics(
                    usage = result.usage,
                    thinking = result.thinkingContent,
                    timings = ExecutionTimings(
                        totalMs = System.currentTimeMillis() - startMs,
                        iterationCount = 1,
                    ),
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
                text = afcResult.text,
                modelId = afcResult.modelId,
                toolCallLog = afcResult.toolCallLog,
                diagnostics = AgentDiagnostics(
                    usage = afcResult.usage,
                    toolCalls = afcResult.toolCallLog,
                    thinking = afcResult.thinkingContent,
                    timings = ExecutionTimings(
                        totalMs = System.currentTimeMillis() - startMs,
                        iterationCount = afcResult.iterationCount,
                    ),
                ),
            )
        }
    }

    /**
     * Send [userMessage] to the model and stream the assistant reply token by token.
     *
     * The flow emits [StreamingChunk]s as they arrive. The last chunk has
     * [StreamingChunk.isFinal] == `true`; its [StreamingChunk.modelId] is populated.
     * The full response text is assembled from deltas and appended to internal history
     * when the flow completes.
     *
     * Cancelling the returned flow cancels the in-flight generation; partial text
     * is still committed to history so the conversation remains coherent.
     *
     * @param userMessage Text from the user.
     * @param options     Per-call inference and tool-calling settings.
     * @return [Flow] of [StreamingChunk]s.
     */
    fun invokeStreaming(
        userMessage: String,
        options: AgentInvokeOptions = AgentInvokeOptions(),
        plugins: PluginRegistry? = null,
    ): Flow<StreamingChunk> {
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
     *
     * Convenience overload — equivalent to `invokeStreaming(template.render(variables), options)`.
     */
    fun invokeStreaming(
        template: KernelPromptTemplate,
        variables: Map<String, Any> = emptyMap(),
        options: AgentInvokeOptions = AgentInvokeOptions(),
    ): Flow<StreamingChunk> = invokeStreaming(template.render(variables), options)

    /**
     * Render [template] with [variables] and send the result as a user message.
     *
     * Convenience overload — equivalent to `invoke(template.render(variables), options)`.
     *
     * @param template  Prompt template to render.
     * @param variables Values substituted into `{{key}}` placeholders.
     * @param options   Per-call inference settings.
     */
    fun invoke(
        template: KernelPromptTemplate,
        variables: Map<String, Any> = emptyMap(),
        options: AgentInvokeOptions = AgentInvokeOptions(),
    ): AgentResponse = invoke(template.render(variables), options)

    /**
     * Resets the agent's conversation history.
     *
     * Clears all accumulated [ChatHistory] messages, including previously injected system
     * instructions. The [instructions] property is retained and will be re-injected as a
     * system message on the next [invoke] or [invokeStreaming] call.
     *
     * Safe to call repeatedly or on an already-empty history.
     *
     * ```kotlin
     * agent.reset()   // start a fresh conversation
     * ```
     */
    fun reset() {
        history.clear()
        lastToolCallLog = emptyList()
    }

    // ── Private helpers ───────────────────────────────────────────────────

    private fun buildTrackingFlow(
        source: Flow<StreamingChunk>,
        assembled: StringBuilder,
    ): Flow<StreamingChunk> = flow {
        source.collect { chunk ->
            if (chunk.textDelta.isNotEmpty()) assembled.append(chunk.textDelta)
            emit(chunk)
        }
    }
}
