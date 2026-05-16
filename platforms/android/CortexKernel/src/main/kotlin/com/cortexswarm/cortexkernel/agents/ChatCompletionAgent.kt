package com.cortexswarm.cortexkernel.agents

import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.history.ChatHistory
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.templates.KernelPromptTemplate

/**
 * Conversational agent backed by an on-device chat-completion connector.
 *
 * Maintains an internal [ChatHistory] across turns. System [instructions] are
 * injected as the first message on the first invocation.
 *
 * Usage:
 * ```kotlin
 * val agent = ChatCompletionAgent(kernel = kernel, instructions = "You are a helpful assistant.")
 * val response = agent.invoke("Hello")
 * println(response.text)
 * ```
 *
 * @param kernel       The kernel that supplies connector and plugin resolution.
 * @param name         Human-readable agent name (surfaced in multi-agent scenarios).
 * @param instructions System prompt / persona instructions prepended to every session.
 */
class ChatCompletionAgent(
    val kernel: CortexKernel,
    val name: String = "Agent",
    val instructions: String = "",
) {
    private val history = ChatHistory()

    /**
     * Send [userMessage] to the model and return the assistant reply.
     *
     * On the first call, [instructions] (if non-blank) are inserted as a system
     * message before the user turn. All subsequent turns accumulate in the same
     * internal history, enabling multi-turn conversations.
     *
     * @param userMessage Text from the user.
     * @param options     Per-call inference settings.
     * @return [AgentResponse] containing the assistant's reply text.
     */
    fun invoke(
        userMessage: String,
        options: AgentInvokeOptions = AgentInvokeOptions(),
    ): AgentResponse {
        if (history.messages.isEmpty() && instructions.isNotBlank()) {
            history.addSystemMessage(instructions)
        }
        history.addUserMessage(userMessage)

        val connector = kernel.getRequiredService<ChatCompletionConnector>()
        val contents = connector.runCompletion(history.messages, options.executionSettings)

        val text = contents.joinToString("") { it.content }
        history.addAssistantMessage(text)

        return AgentResponse(text = text, modelId = contents.firstOrNull()?.modelId)
    }

    /**
     * Render [template] with [variables] and send the result as a user message.
     *
     * Convenience overload — equivalent to `invoke(template.render(variables), options)`.
     *
     * @param template  Prompt template to render.
     * @param variables Values substituted into `{{key}}` placeholders.
     * @param options   Per-call inference settings.
     */
    fun invoke(
        template: KernelPromptTemplate,
        variables: Map<String, Any> = emptyMap(),
        options: AgentInvokeOptions = AgentInvokeOptions(),
    ): AgentResponse = invoke(template.render(variables), options)
}
