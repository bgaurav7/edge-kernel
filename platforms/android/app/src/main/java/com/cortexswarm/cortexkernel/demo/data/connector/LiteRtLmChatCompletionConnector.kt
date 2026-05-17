package com.cortexswarm.cortexkernel.demo.data.connector

import android.content.Context
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatMessage
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ExecutionSettings
import com.cortexswarm.com.cortexswarm.cortexkernel.core.InferenceResult
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ModelInfo
import com.cortexswarm.com.cortexswarm.cortexkernel.core.StreamChunk
import com.cortexswarm.com.cortexswarm.cortexkernel.core.StreamingListener
import com.cortexswarm.com.cortexswarm.cortexkernel.core.TokenUsage
import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Adapts Core [LiteRtLmChatCompletion] to the SDK [ChatCompletionConnector] contract.
 */
class LiteRtLmChatCompletionConnector(
    private val context: Context,
) : ChatCompletionConnector {

    override fun runCompletion(
        messages: List<ChatMessage>,
        settings: ExecutionSettings,
    ): InferenceResult {
        val engine = LiteRtLmConnectorFactory.chatCompletion(context)
        return engine.runCompletion(messages, settings)
    }

    override fun runCompletionStreaming(
        messages: List<ChatMessage>,
        settings: ExecutionSettings,
    ): Flow<StreamChunk> = callbackFlow {
        val engine = LiteRtLmConnectorFactory.chatCompletion(context)
        val listener = object : StreamingListener {
            override fun onChunk(chunk: StreamChunk) {
                trySend(chunk)
            }

            override fun onComplete(usage: TokenUsage?) {
                close()
            }

            override fun onError(message: String) {
                close(RuntimeException(message))
            }
        }
        try {
            engine.runCompletionStreaming(messages, settings, listener)
        } catch (e: Exception) {
            close(e)
        }
        awaitClose { }
    }

    override fun fetchModelInfo(): ModelInfo =
        LiteRtLmConnectorFactory.chatCompletion(context).fetchModelInfo()
}
