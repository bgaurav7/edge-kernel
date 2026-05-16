package com.cortexswarm.cortexkernel.connectors

import com.cortexswarm.cortexkernel.history.ChatMessage

/**
 * Inference parameters forwarded to the backend on each completion request.
 *
 * All fields are optional; unset values defer to the connector's own defaults.
 */
data class ExecutionSettings(
    val maxTokens: Int? = null,
    val temperature: Double? = null,
    val topP: Double? = null,
)

/**
 * A single content block returned by the model.
 *
 * For Phase 1, only text completions are produced. Future phases add tool-call
 * and streaming variants.
 */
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
     * Run a single completion turn and return all response content blocks.
     *
     * Implementations are expected to be blocking; callers should dispatch to
     * an appropriate coroutine dispatcher (e.g. [kotlinx.coroutines.Dispatchers.IO]).
     */
    fun runCompletion(
        messages: List<ChatMessage>,
        settings: ExecutionSettings = ExecutionSettings(),
    ): List<ChatMessageContent>
}
