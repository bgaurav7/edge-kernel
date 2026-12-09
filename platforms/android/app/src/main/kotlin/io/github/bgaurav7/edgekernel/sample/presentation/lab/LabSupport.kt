package io.github.bgaurav7.edgekernel.sample.presentation.lab

import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.agents.AgentInvokeOptions
import io.github.bgaurav7.edgekernel.agents.ChatCompletionAgent
import io.github.bgaurav7.edgekernel.connectors.defaultExecutionSettings

/** First reply text of one fresh agent: short, steady answers (temperature 0) for scoring screens. */
internal suspend fun askOnce(kernel: Kernel, prompt: String, maxTokens: Int, prepare: (ChatCompletionAgent) -> Unit = {}): String {
    val agent = ChatCompletionAgent(kernel)
    prepare(agent)
    val settings = defaultExecutionSettings().also { it.maxTokens = maxTokens; it.temperature = 0f }
    return agent.invoke(prompt, AgentInvokeOptions(executionSettings = settings)).result.text
}
