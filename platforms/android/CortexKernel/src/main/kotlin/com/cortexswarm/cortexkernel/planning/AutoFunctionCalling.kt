package com.cortexswarm.cortexkernel.planning

import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.connectors.StreamingChunk
import com.cortexswarm.cortexkernel.connectors.ToolDefinition
import com.cortexswarm.cortexkernel.connectors.ToolParameterSchema
import com.cortexswarm.cortexkernel.diagnostics.TokenUsage
import com.cortexswarm.cortexkernel.history.ChatHistory
import com.cortexswarm.cortexkernel.plugins.FunctionResult
import com.cortexswarm.cortexkernel.plugins.PluginRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Drives the automatic tool-call dispatch loop for [com.cortexswarm.cortexkernel.agents.ChatCompletionAgent].
 *
 * ### Loop behaviour
 *
 * 1. Derives [ToolDefinition]s from all registered plugins.
 * 2. Injects tool schemas into [ExecutionSettings] and submits to the connector.
 * 3. If the model returns [com.cortexswarm.cortexkernel.connectors.InferenceResult.toolCalls]:
 *    - Appends an assistant-with-tool-calls message to [ChatHistory].
 *    - Invokes each requested function via [PluginRegistry].
 *    - Appends a Tool result message for each call.
 *    - Repeats from step 2.
 * 4. When the model returns a text response, the loop exits.
 * 5. If [maxIterations] is exhausted, one final call is made *without* tool schemas
 *    to force a plain text response.
 *
 * @param maxIterations Maximum number of connector round-trips before the loop is forced
 *                      to terminate. Prevents infinite loops when a model repeatedly
 *                      requests the same tool. Default is [DEFAULT_MAX_ITERATIONS].
 */
class AutoFunctionCalling(
    val maxIterations: Int = DEFAULT_MAX_ITERATIONS,
) {

    /**
     * Executes the tool-call loop, mutating [history] in place.
     *
     * @param history  Conversation history; tool-call and tool-result messages are appended here.
     * @param connector Backend connector used for each completion turn.
     * @param plugins  Registry of callable plugins; functions are resolved by fully-qualified name.
     * @param settings Caller-supplied inference settings (tools are injected on top).
     * @return [AutoFunctionCallingResult] with the final text, model ID, and audit log.
     */
    fun execute(
        history: ChatHistory,
        connector: ChatCompletionConnector,
        plugins: PluginRegistry,
        settings: ExecutionSettings = ExecutionSettings(),
    ): AutoFunctionCallingResult {
        val toolDefs = buildToolDefinitions(plugins)
        val settingsWithTools = settings.copy(tools = toolDefs)
        val toolCallLog = mutableListOf<ToolCallRecord>()
        var accumulatedUsage: TokenUsage? = null

        repeat(maxIterations) { iteration ->
            val result = connector.runCompletion(history.messages, settingsWithTools)
            accumulatedUsage = accumulatedUsage?.let { it + (result.usage ?: TokenUsage()) }
                ?: result.usage

            if (!result.hasToolCalls) {
                return AutoFunctionCallingResult(
                    text = result.text ?: "",
                    modelId = result.modelId,
                    toolCallLog = toolCallLog,
                    iterationCount = iteration + 1,
                    usage = accumulatedUsage,
                    thinkingContent = result.thinkingContent,
                )
            }

            history.addAssistantWithToolCallsMessage(result.toolCalls)

            for (call in result.toolCalls) {
                val (pluginName, functionName) = parseToolName(call.name)
                val fnResult = try {
                    plugins.getFunction(pluginName, functionName)
                        ?.invoke(call.arguments)
                        ?: FunctionResult.Error("Function '${call.name}' not found in registry.")
                } catch (e: Exception) {
                    FunctionResult.Error("Invocation of '${call.name}' failed: ${e.message}", e)
                }

                val resultText = fnResult.toString()
                history.addToolResultMessage(call.id, resultText)
                toolCallLog += ToolCallRecord(call, resultText)
            }
        }

        // Max iterations reached — strip tool schemas so the model must produce text.
        val finalResult = connector.runCompletion(history.messages, settings)
        accumulatedUsage = accumulatedUsage?.let { it + (finalResult.usage ?: TokenUsage()) }
            ?: finalResult.usage
        return AutoFunctionCallingResult(
            text = finalResult.text ?: "Max iterations reached without a final text response.",
            modelId = finalResult.modelId,
            toolCallLog = toolCallLog,
            iterationCount = maxIterations,
            usage = accumulatedUsage,
            thinkingContent = finalResult.thinkingContent,
        )
    }

    /**
     * Executes the tool-call loop with streaming on the final text turn.
     *
     * Tool-call iterations run non-streaming (responses are structural JSON).
     * Once the model is ready to emit a final text response, that turn is
     * streamed via [ChatCompletionConnector.runCompletionStreaming].
     *
     * @return [Flow] of [StreamingChunk]s for the final assistant response.
     *         [StreamingChunk.isFinal] signals end of stream.
     *         [AutoFunctionCallingResult] is assembled in the final sentinel chunk
     *         but callers receive it via the [onComplete] callback if needed;
     *         the flow itself carries deltas + the final chunk.
     */
    fun executeStreaming(
        history: ChatHistory,
        connector: ChatCompletionConnector,
        plugins: PluginRegistry,
        settings: ExecutionSettings = ExecutionSettings(),
        outLog: MutableList<ToolCallRecord>? = null,
    ): Flow<StreamingChunk> = flow {
        val toolDefs = buildToolDefinitions(plugins)
        val settingsWithTools = settings.copy(tools = toolDefs)
        val toolCallLog = outLog ?: mutableListOf<ToolCallRecord>()

        // Run tool-call loop non-streaming until no more tool calls remain.
        for (iteration in 0 until maxIterations) {
            val result = connector.runCompletion(history.messages, settingsWithTools)

            if (!result.hasToolCalls) {
                // No tool calls — stream the final text turn.
                connector.runCompletionStreaming(history.messages, settingsWithTools)
                    .collect { chunk ->
                        emit(
                            if (chunk.isFinal) {
                                chunk.copy(modelId = chunk.modelId ?: result.modelId)
                            } else {
                                chunk
                            },
                        )
                    }
                return@flow
            }

            history.addAssistantWithToolCallsMessage(result.toolCalls)

            for (call in result.toolCalls) {
                val (pluginName, functionName) = parseToolName(call.name)
                val fnResult = try {
                    plugins.getFunction(pluginName, functionName)
                        ?.invoke(call.arguments)
                        ?: FunctionResult.Error("Function '${call.name}' not found in registry.")
                } catch (e: Exception) {
                    FunctionResult.Error("Invocation of '${call.name}' failed: ${e.message}", e)
                }
                val resultText = fnResult.toString()
                history.addToolResultMessage(call.id, resultText)
                toolCallLog += ToolCallRecord(call, resultText)
            }
        }

        // Max iterations — strip tool schemas, stream the forced final turn.
        connector.runCompletionStreaming(history.messages, settings).collect { emit(it) }
    }

    // ── Private helpers ───────────────────────────────────────────────────

    private fun buildToolDefinitions(plugins: PluginRegistry): List<ToolDefinition> =
        plugins.allFunctions().map { meta ->
            ToolDefinition(
                name = meta.fullyQualifiedName,
                description = meta.description,
                parameters = meta.parameters.map { p ->
                    ToolParameterSchema(
                        name = p.name,
                        description = p.description,
                        isRequired = p.isRequired,
                    )
                },
            )
        }

    /**
     * Splits a fully-qualified tool name into (pluginName, functionName).
     * Falls back to (name, name) for unqualified names.
     */
    private fun parseToolName(name: String): Pair<String, String> {
        val dot = name.indexOf('.')
        return if (dot >= 0) {
            name.substring(0, dot) to name.substring(dot + 1)
        } else {
            name to name
        }
    }

    companion object {
        /** Default cap on connector round-trips per [execute] call. */
        const val DEFAULT_MAX_ITERATIONS = 10
    }
}
