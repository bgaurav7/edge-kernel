package io.github.bgaurav7.edgekernel.runtime

import io.github.bgaurav7.edgekernel.core.runtime.InferenceRuntime
import io.github.bgaurav7.edgekernel.core.runtime.InferenceSession
import io.github.bgaurav7.edgekernel.core.runtime.SessionOptions
import io.github.bgaurav7.edgekernel.history.ChatHistory
import java.util.UUID

/**
 * One conversation: a runtime session and the history that goes with it.
 *
 * Build the connector from [session] (`LiteRtLm.makeChatCompletion(thread.session, settings)`)
 * and give the agent [history]. Only requests made through [session] are stopped by [cancel].
 *
 * The session's `agentScopeTag` is [id] unless [options] already has one, so
 * `InferenceRuntime.cancelAgentScope(id)` reaches this thread too.
 */
class AgentThread(
    runtime: InferenceRuntime,
    modelPath: String,
    val id: String = UUID.randomUUID().toString(),
    options: SessionOptions = SessionOptionsDefaults.interactive(),
    val history: ChatHistory = ChatHistory(),
) : AutoCloseable {
    private val handle = SessionHandle(
        runtime.createSession(
            modelPath,
            sessionOptions(options.priority, options.tag, options.backgroundExecution, options.agentScopeTag ?: id),
        )
    )

    val session: InferenceSession get() = handle.session

    /** Cancels in-flight requests. The thread stays usable. */
    fun cancel() = session.cancel()

    /** Closes the session once. The history stays readable. */
    override fun close() = handle.close()
}
