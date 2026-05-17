package com.cortexswarm.cortexkernel.connectors

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatMessage
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ExecutionSettings
import com.cortexswarm.com.cortexswarm.cortexkernel.core.FinishReason
import com.cortexswarm.com.cortexswarm.cortexkernel.core.InferenceResult
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ModelInfo
import com.cortexswarm.com.cortexswarm.cortexkernel.core.StreamChunk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Contract for on-device (or remote) chat-completion backends.
 *
 * Uses [CortexKernelCore][com.cortexswarm.com.cortexswarm.cortexkernel.core] types as the
 * canonical AI model layer. Connector implementations wrap the Core C++/native layer and
 * expose a coroutine-friendly Kotlin surface.
 *
 * The primary concrete implementation is `LiteRtLmChatCompletion` from
 * `CortexKernelAiLiteRtLm`. This interface keeps `cortexkernel` free of native
 * dependencies at the API boundary.
 */
interface ChatCompletionConnector {

    /**
     * Run a single completion turn and return a structured [InferenceResult].
     *
     * The result contains either a final text response or a list of [com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolCall]
     * requests when [InferenceResult.finishReason] is [FinishReason.TOOL_CALL].
     * [com.cortexswarm.cortexkernel.planning.AutoFunctionCalling] drives the multi-turn
     * loop based on the result type.
     *
     * Implementations are expected to be blocking; callers should dispatch to an
     * appropriate coroutine dispatcher (e.g. [kotlinx.coroutines.Dispatchers.IO]).
     */
    fun runCompletion(
        messages: List<ChatMessage>,
        settings: ExecutionSettings = defaultExecutionSettings(),
    ): InferenceResult

    /**
     * Stream a completion turn as a sequence of [StreamChunk]s.
     *
     * Each chunk carries a [StreamChunk.text] delta. The final chunk has
     * [StreamChunk.finishReason] populated, signalling end of stream.
     * Use the [isFinal] extension property for convenient termination checks.
     *
     * The default implementation converts a blocking [runCompletion] call into a
     * two-chunk flow (text + final sentinel), giving non-streaming connectors automatic
     * compatibility. Override for true token-by-token streaming.
     */
    fun runCompletionStreaming(
        messages: List<ChatMessage>,
        settings: ExecutionSettings = defaultExecutionSettings(),
    ): Flow<StreamChunk> = flow {
        val result = runCompletion(messages, settings)
        var index = 0
        if (result.text.isNotEmpty()) {
            emit(StreamChunk(result.text, index++, emptyMap()))
        }
        val finalChunk = StreamChunk("", index, emptyMap())
        finalChunk.finishReason = result.finishReason
        emit(finalChunk)
    }

    /**
     * Returns identity and capability metadata for the loaded model.
     *
     * May be called at any time after the connector is initialised. Connectors backed
     * by on-device models typically return static information; cloud connectors may
     * perform a lightweight network probe.
     */
    fun fetchModelInfo(): ModelInfo
}
