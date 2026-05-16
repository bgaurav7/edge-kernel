package com.cortexswarm.cortexkernel.agents

import com.cortexswarm.cortexkernel.history.ChatHistory
import com.cortexswarm.cortexkernel.kernel.CortexKernel

/**
 * Conversational agent backed by an on-device chat-completion connector.
 *
 * Wraps [CortexKernel] to provide a stateful, turn-based conversation loop with
 * optional automatic function calling via registered plugins.
 *
 * @param kernel The kernel that supplies connector and plugin resolution.
 * @param name   Human-readable agent name (surfaced in multi-agent scenarios).
 * @param instructions System prompt / persona instructions for this agent.
 */
class ChatCompletionAgent(
    val kernel: CortexKernel,
    val name: String = "Agent",
    val instructions: String = "",
) {
    // TODO(MVP): invoke(history, settings) -> Flow<StreamingChatMessageContent>
    // TODO(MVP): auto function-calling loop with AutoFunctionCalling
}
