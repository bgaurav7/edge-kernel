package io.github.bgaurav7.edgekernel

import io.github.bgaurav7.edgekernel.core.runtime.ExecutionPriority
import io.github.bgaurav7.edgekernel.kernel.ServiceRegistry
import io.github.bgaurav7.edgekernel.plugins.PluginRegistry
import io.github.bgaurav7.edgekernel.core.runtime.InferenceRuntime
import io.github.bgaurav7.edgekernel.core.runtime.InferenceSession
import io.github.bgaurav7.edgekernel.core.runtime.RuntimeDiagnostics
import io.github.bgaurav7.edgekernel.core.runtime.SessionMetadata
import io.github.bgaurav7.edgekernel.core.runtime.SessionOptions
import io.github.bgaurav7.edgekernel.agents.ChatCompletionAgent
import io.github.bgaurav7.edgekernel.runtime.AgentThread
import io.github.bgaurav7.edgekernel.runtime.sessionOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test

private class ThreadSession : InferenceSession {
    var cancels = 0
    var closes = 0
    override val id: String = "s"
    override val metadata: SessionMetadata get() = error("not used")
    override fun cancel() { cancels++ }
    override fun close() { closes++ }
}

private class ThreadRuntime : InferenceRuntime {
    val sessions = mutableListOf<ThreadSession>()
    val options = mutableListOf<SessionOptions>()
    override val isInitialized: Boolean = true
    override val diagnostics: RuntimeDiagnostics get() = error("not used")
    override fun createSession(modelPath: String, options: SessionOptions): InferenceSession {
        this.options += options
        return ThreadSession().also { sessions += it }
    }
    override fun cancelAgentScope(scopeTag: String) {}
    override fun getActiveSessionCount(): Int = 0
}

class AgentThreadTest {

    @Test
    fun `thread id becomes the scope tag and other options are kept`() {
        val runtime = ThreadRuntime()
        val given = sessionOptions(priority = ExecutionPriority.BACKGROUND, tag = "t", backgroundExecution = true)

        AgentThread(runtime, "model", id = "chat-1", options = given)

        val used = runtime.options.single()
        assertEquals("chat-1", used.agentScopeTag)
        assertEquals(ExecutionPriority.BACKGROUND, used.priority)
        assertEquals("t", used.tag)
        assertEquals(true, used.backgroundExecution)
        assertEquals(null, given.agentScopeTag)
    }

    @Test
    fun `a scope tag set by the caller wins`() {
        val runtime = ThreadRuntime()

        AgentThread(runtime, "model", options = sessionOptions(agentScopeTag = "group"))

        assertEquals("group", runtime.options.single().agentScopeTag)
    }

    @Test
    fun `cancel keeps the session open and close closes once`() {
        val runtime = ThreadRuntime()
        val thread = AgentThread(runtime, "model")

        thread.cancel()
        thread.close()
        thread.close()

        assertEquals(1, runtime.sessions.single().cancels)
        assertEquals(1, runtime.sessions.single().closes)
        assertSame(runtime.sessions.single(), thread.session)
    }

    @Test
    fun `threads have their own id and history`() {
        val runtime = ThreadRuntime()
        val first = AgentThread(runtime, "model")
        val second = AgentThread(runtime, "model")

        first.history.addUserMessage("hi")

        assertNotEquals(first.id, second.id)
        assertEquals(0, second.history.messages.size)
    }

    @Test
    fun `an agent uses the history it is given`() {
        val thread = AgentThread(ThreadRuntime(), "model")

        val agent = ChatCompletionAgent(Kernel(ServiceRegistry(), PluginRegistry()), history = thread.history)

        assertSame(thread.history, agent.history)
    }
}
