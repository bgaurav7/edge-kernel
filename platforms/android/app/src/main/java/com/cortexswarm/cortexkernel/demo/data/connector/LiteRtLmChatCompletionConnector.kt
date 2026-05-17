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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/**
 * Adapts Core [LiteRtLmChatCompletion] to the SDK [ChatCompletionConnector] contract.
 *
 * JNI [LiteRtLmChatCompletion.runCompletionStreaming] may return before native callbacks finish.
 * Keep the flow open until [StreamingListener.onComplete] or [StreamingListener.onError].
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
    ): Flow<StreamChunk> = channelFlow {
        val engine = LiteRtLmConnectorFactory.chatCompletion(context)
        val inferenceDone = CompletableDeferred<Unit>()
        var streamError: Throwable? = null

        launch(Dispatchers.IO) {
            try {
                engine.runCompletionStreaming(
                    messages,
                    settings,
                    object : StreamingListener {
                        override fun onChunk(chunk: StreamChunk) {
                            trySend(chunk)
                        }

                        override fun onComplete(usage: TokenUsage?) {
                            inferenceDone.complete(Unit)
                        }

                        override fun onError(message: String) {
                            streamError = RuntimeException(message)
                            inferenceDone.complete(Unit)
                        }
                    },
                )
            } catch (e: Exception) {
                streamError = e
                if (!inferenceDone.isCompleted) {
                    inferenceDone.complete(Unit)
                }
            }
        }

        inferenceDone.await()
        streamError?.let { throw it }
    }.flowOn(Dispatchers.IO)

    override fun fetchModelInfo(): ModelInfo =
        LiteRtLmConnectorFactory.chatCompletion(context).fetchModelInfo()
}
