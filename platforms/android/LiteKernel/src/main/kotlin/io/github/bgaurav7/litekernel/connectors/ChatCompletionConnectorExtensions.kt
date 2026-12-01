package io.github.bgaurav7.litekernel.connectors

import io.github.bgaurav7.litekernel.connectors.ChatCompletionConnector
import io.github.bgaurav7.litekernel.connectors.StreamingListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn

fun ChatCompletionConnector.runCompletionStreamingFlow(
    history: List<ChatMessage>,
    settings: ExecutionSettings
): Flow<StreamChunk> = callbackFlow {
    var lastIndex = 0
    // Track whether the last chunk had CANCELLED finish reason so onError can
    // be mapped to CancellationException instead of a generic error.
    var lastFinishReason: FinishReason? = null

    val listener = object : StreamingListener {
        override fun onChunk(chunk: StreamChunk) {
            lastIndex = chunk.index
            lastFinishReason = chunk.finishReason
            trySend(chunk)
        }

        override fun onComplete(usage: TokenUsage?) {
            if (usage != null) {
                // If usage is provided on complete, emit it in a final metadata-only chunk
                // if it hasn't been emitted yet.
                trySend(StreamChunk("", lastIndex + 1, usage.toStreamingMetadata()))
            }
            close()
        }

        override fun onError(message: String) {
            if (lastFinishReason == FinishReason.CANCELLED) {
                // Native side emitted a CANCELLED chunk before on_error — propagate
                // as CancellationException so coroutine structured concurrency is correct.
                close(kotlinx.coroutines.CancellationException("streaming cancelled"))
            } else {
                val detail = message.ifBlank {
                    "Native connector returned an error during streaming."
                }
                close(Exception(detail))
            }
        }
    }

    // Core connector call
    runCompletionStreaming(history, settings, listener)

    // JNI cases might return from runCompletionStreaming before onComplete is called
    // callbackFlow keeps the block open until close() is called.

    awaitClose {
        // Signal native layer to stop generation when the coroutine is cancelled.
        cancel()
    }
}.flowOn(Dispatchers.IO)
