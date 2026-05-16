package com.cortexswarm.cortexkernel.demo.data.connector

import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.connectors.InferenceResult
import com.cortexswarm.cortexkernel.history.ChatMessage

/**
 * Simulated connector for demo builds.
 *
 * Replace with a real [ChatCompletionConnector] from `cortexkernel-core` in [AppContainer].
 */
class StubConnector : ChatCompletionConnector {

    private val replies = listOf(
        "Hello! I'm a stub connector. Connect a real LiteRT-LM model to enable on-device AI.",
        "CortexKernel Phase 2 is working. ChatCompletionAgent is managing this conversation.",
        "Multi-turn history is active — I remember our previous messages within this session.",
        "This is a simulated response. Plug in a real ChatCompletionConnector for live inference.",
        "The kernel, service registry, and agent layer are all wired up correctly.",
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

    companion object {
        const val MODEL_ID = "stub-v1"
        const val CONNECTOR_NAME = "StubConnector (demo)"
    }
}
