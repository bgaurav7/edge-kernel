package io.github.bgaurav7.edgekernel.agents

import io.github.bgaurav7.edgekernel.connectors.makeInferenceResult

/** What an [InvokeFilter] sees and may change: the user prompt and the invoke options. */
data class InvokeContext(val prompt: String, val options: AgentInvokeOptions)

/**
 * Wraps one [ChatCompletionAgent.invoke]: runs before the model, sees the answer after.
 *
 * Call [next] to continue (with the same or a changed [InvokeContext]). Return without calling
 * it to block: the model is not called and the history is not touched; use [InvokeFilter.blocked]
 * to build the reply. A filter that throws also stops the invoke and the exception reaches the
 * caller. The first registered filter is the outermost. Streaming invokes are not filtered.
 */
fun interface InvokeFilter {
    fun invoke(context: InvokeContext, next: (InvokeContext) -> AgentResponse): AgentResponse

    companion object {
        /** A reply for a blocked invoke: [reason] is the text; no model ran. */
        fun blocked(reason: String): AgentResponse = AgentResponse(makeInferenceResult(reason))
    }
}
