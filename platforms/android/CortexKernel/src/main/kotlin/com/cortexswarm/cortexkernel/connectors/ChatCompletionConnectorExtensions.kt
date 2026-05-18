package com.cortexswarm.cortexkernel.connectors

import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.StreamingListener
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

    val listener = object : StreamingListener {
        override fun onChunk(chunk: StreamChunk) {
            lastIndex = chunk.index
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
            val detail = message.ifBlank {
                "Native connector returned an error during streaming."
            }
            close(Exception(detail))
        }
    }

    // Core connector call
    runCompletionStreaming(history, settings, listener)

    // JNI cases might return from runCompletionStreaming before onComplete is called
    // callbackFlow keeps the block open until close() is called.

    awaitClose {
        // Nothing to clean up specifically as the native layer manages itself.
    }
}.flowOn(Dispatchers.IO)
