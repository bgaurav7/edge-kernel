package com.cortexswarm.cortexkernel.connectors

import com.cortexswarm.cortexkernel.diagnostics.TokenUsage
import com.cortexswarm.cortexkernel.history.ChatMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Inference parameters forwarded to the backend on each completion request.
 *
 * @param maxTokens   Hard cap on the number of tokens the model may generate.
 * @param temperature Sampling temperature (0.0 = deterministic, 1.0 = creative).
 * @param topP        Nucleus-sampling cutoff.
 * @param tools       Tool schemas injected by [com.cortexswarm.cortexkernel.planning.AutoFunctionCalling].
 *                    Empty when no plugins are registered or tool calling is disabled.
 */
data class ExecutionSettings(
    val maxTokens: Int? = null,
    val temperature: Double? = null,
    val topP: Double? = null,
    val tools: List<ToolDefinition> = emptyList(),
)

/**
 * Structured result of a single completion turn.
 *
 * A turn produces either a final text response or one or more tool-call requests.
 * Both fields are never populated simultaneously.
 *
 * @param text            Final assistant text, present when the model is done reasoning.
 * @param toolCalls       Non-empty when the model requests function invocations.
 * @param modelId         Identifier of the model that produced this result.
 * @param usage           Token counts for this turn; null when the connector does not report usage.
 * @param thinkingContent Chain-of-thought / reasoning content produced before the final answer;
 *                        null when the connector does not expose thinking output.
 */
data class InferenceResult(
    val text: String? = null,
    val toolCalls: List<ToolCall> = emptyList(),
    val modelId: String? = null,
    val usage: TokenUsage? = null,
    val thinkingContent: String? = null,
) {
    val hasToolCalls: Boolean get() = toolCalls.isNotEmpty()
    val isTextResponse: Boolean get() = !hasToolCalls
}

/**
 * Kept for source compatibility with pre-Phase-5 connectors.
 *
 * New code should return [InferenceResult] from [ChatCompletionConnector.runCompletion].
 */
@Deprecated(
    message = "Use InferenceResult instead.",
    replaceWith = ReplaceWith("InferenceResult"),
)
data class ChatMessageContent(
    val content: String,
    val modelId: String? = null,
)

/**
 * Contract for on-device (or remote) chat-completion backends.
 *
 * The primary implementation lives in `cortexkernel-core` and wraps the
 * LiteRT-LM / LimeIDL C++ layer. This interface keeps `cortexkernel` free of
 * native dependencies at the API boundary.
 */
interface ChatCompletionConnector {

    /**
     * Run a single completion turn and return a structured [InferenceResult].
     *
     * The result contains either a final text response or a list of [ToolCall]
     * requests. [com.cortexswarm.cortexkernel.planning.AutoFunctionCalling] drives
     * the multi-turn loop based on the result type.
     *
     * Implementations are expected to be blocking; callers should dispatch to
     * an appropriate coroutine dispatcher (e.g. [kotlinx.coroutines.Dispatchers.IO]).
     */
    fun runCompletion(
        messages: List<ChatMessage>,
        settings: ExecutionSettings = ExecutionSettings(),
    ): InferenceResult

    /**
     * Stream a completion turn as a sequence of [StreamingChunk]s.
     *
     * Each chunk carries a [StreamingChunk.textDelta] fragment. The final chunk has
     * [StreamingChunk.isFinal] set to `true` and carries the [StreamingChunk.modelId].
     *
     * The default implementation converts a blocking [runCompletion] call into a
     * single-chunk flow, giving non-streaming connectors automatic compatibility.
     * Override for true token-by-token streaming.
     *
     * Callers must collect this flow on an IO-capable dispatcher.
     */
    fun runCompletionStreaming(
        messages: List<ChatMessage>,
        settings: ExecutionSettings = ExecutionSettings(),
    ): Flow<StreamingChunk> = flow {
        val result = runCompletion(messages, settings)
        val text = result.text ?: ""
        if (text.isNotEmpty()) {
            emit(StreamingChunk(textDelta = text))
        }
        emit(StreamingChunk(textDelta = "", isFinal = true, modelId = result.modelId))
    }
}
