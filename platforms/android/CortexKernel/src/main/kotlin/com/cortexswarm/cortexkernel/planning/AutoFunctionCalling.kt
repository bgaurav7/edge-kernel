package com.cortexswarm.cortexkernel.planning

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ExecutionSettings
import com.cortexswarm.com.cortexswarm.cortexkernel.core.FinishReason
import com.cortexswarm.com.cortexswarm.cortexkernel.core.StreamChunk
import com.cortexswarm.com.cortexswarm.cortexkernel.core.TokenUsage
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolDefinition
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolParameter
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolParameterType
import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.isFinal
import com.cortexswarm.cortexkernel.connectors.hasToolCalls
import com.cortexswarm.cortexkernel.connectors.plus
import com.cortexswarm.cortexkernel.connectors.thinkingContent
import com.cortexswarm.cortexkernel.history.ChatHistory
import com.cortexswarm.cortexkernel.plugins.FunctionResult
import com.cortexswarm.cortexkernel.plugins.PluginRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Drives the automatic tool-call dispatch loop for [com.cortexswarm.cortexkernel.agents.ChatCompletionAgent].
 *
 * Uses canonical Core types for tool schemas and invocations.
 *
 * ### Loop behaviour
 *
 * 1. Derives [ToolDefinition]s from all registered plugins.
 * 2. Injects tool schemas into [ExecutionSettings] and submits to the connector.
 * 3. If the model returns tool calls ([FinishReason.TOOL_CALL]):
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
        settings: ExecutionSettings = ExecutionSettings(0.0f, 0, 1.0f, emptyList(), 1, emptyList()),
    ): AutoFunctionCallingResult {
        val toolDefs = buildToolDefinitions(plugins)
        val settingsWithTools = copySettingsWithTools(settings, toolDefs)
        val toolCallLog = mutableListOf<ToolCallRecord>()
        var accumulatedUsage: TokenUsage? = null

        repeat(maxIterations) { iteration ->
            val result = connector.runCompletion(history.messages, settingsWithTools)
            accumulatedUsage = accumulatedUsage
                ?.let { it + (result.usage ?: TokenUsage(0, 0, 0)) }
                ?: result.usage

            if (!result.hasToolCalls) {
                return AutoFunctionCallingResult(
                    text = result.text,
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
                history.addToolResultMessage(call.id, call.name, resultText, fnResult is FunctionResult.Error)
                toolCallLog += ToolCallRecord(call, resultText)
            }
        }

        // Max iterations reached — strip tool schemas so the model must produce text.
        val finalResult = connector.runCompletion(history.messages, settings)
        accumulatedUsage = accumulatedUsage
            ?.let { it + (finalResult.usage ?: TokenUsage(0, 0, 0)) }
            ?: finalResult.usage
        return AutoFunctionCallingResult(
            text = finalResult.text.ifBlank { "Max iterations reached without a final text response." },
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
     * @return [Flow] of [StreamChunk]s for the final assistant response.
     *         The final chunk has [StreamChunk.finishReason] set; use [isFinal] to detect it.
     */
    fun executeStreaming(
        history: ChatHistory,
        connector: ChatCompletionConnector,
        plugins: PluginRegistry,
        settings: ExecutionSettings = ExecutionSettings(0.0f, 0, 1.0f, emptyList(), 1, emptyList()),
        outLog: MutableList<ToolCallRecord>? = null,
    ): Flow<StreamChunk> = flow {
        val toolDefs = buildToolDefinitions(plugins)
        val settingsWithTools = copySettingsWithTools(settings, toolDefs)
        val toolCallLog = outLog ?: mutableListOf<ToolCallRecord>()
        var chunkIndex = 0

        for (iteration in 0 until maxIterations) {
            val result = connector.runCompletion(history.messages, settingsWithTools)

            if (!result.hasToolCalls) {
                // No tool calls — emit the already-obtained result as a synthetic stream
                // to avoid a second connector round-trip for text-only turns.
                if (result.text.isNotEmpty()) {
                    emit(StreamChunk(result.text, chunkIndex++, emptyMap()))
                }
                val finalChunk = StreamChunk("", chunkIndex, emptyMap())
                finalChunk.finishReason = result.finishReason
                emit(finalChunk)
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
                history.addToolResultMessage(call.id, call.name, resultText, fnResult is FunctionResult.Error)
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
                    ToolParameter(
                        name = p.name,
                        description = p.description,
                        type = ToolParameterType.STRING,
                        required = p.isRequired,
                        enumValues = emptyList(),
                    )
                },
            )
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
            tools,
        )
        copy.toolChoice = settings.toolChoice
        copy.constrainedDecoding = settings.constrainedDecoding
        copy.enableThinking = settings.enableThinking
        return copy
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
