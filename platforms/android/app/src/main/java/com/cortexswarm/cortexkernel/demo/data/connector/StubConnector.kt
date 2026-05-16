package com.cortexswarm.cortexkernel.demo.data.connector

import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.connectors.InferenceResult
import com.cortexswarm.cortexkernel.connectors.StreamingChunk
import com.cortexswarm.cortexkernel.history.ChatMessage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Simulated connector for demo builds.
 *
 * Replace with a real [ChatCompletionConnector] from `cortexkernel-core` in [AppContainer].
 */
class StubConnector : ChatCompletionConnector {

    private val replies = listOf(
        "Hello! I'm a stub connector. Connect a real LiteRT-LM model to enable on-device AI.",
        "CortexKernel Phase 6 is streaming! Chunks arrive token-by-token as the model generates them.",
        "Multi-turn history is active — I remember our previous messages within this session.",
        "This is a simulated streaming response. Plug in a real connector for live inference.",
        "The kernel, service registry, agent, and streaming layer are all wired up correctly.",
    )
    private var index = 0

    override fun runCompletion(
        messages: List<ChatMessage>,
        settings: ExecutionSettings,
    ): InferenceResult {
        Thread.sleep(700)
        return InferenceResult(
            text = replies[index++ % replies.size],
            modelId = MODEL_ID,
        )
    }

    /**
     * Word-by-word streaming simulation. Emits one word every [WORD_DELAY_MS] ms,
     * then a final sentinel chunk.
     */
    override fun runCompletionStreaming(
        messages: List<ChatMessage>,
        settings: ExecutionSettings,
    ): Flow<StreamingChunk> = flow {
        val reply = replies[index++ % replies.size]
        val words = reply.split(" ")
        words.forEachIndexed { i, word ->
            val delta = if (i == 0) word else " $word"
            emit(StreamingChunk(textDelta = delta))
            delay(WORD_DELAY_MS)
        }
        emit(StreamingChunk(textDelta = "", isFinal = true, modelId = MODEL_ID))
    }

    companion object {
        const val MODEL_ID = "stub-v1"
        const val CONNECTOR_NAME = "StubConnector (demo)"
        private const val WORD_DELAY_MS = 60L
    }
}
