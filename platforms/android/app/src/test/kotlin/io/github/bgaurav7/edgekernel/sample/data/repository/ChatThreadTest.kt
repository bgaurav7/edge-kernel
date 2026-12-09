package io.github.bgaurav7.edgekernel.sample.data.repository

import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.core.runtime.InferenceRuntime
import io.github.bgaurav7.edgekernel.core.runtime.InferenceSession
import io.github.bgaurav7.edgekernel.core.runtime.RuntimeDiagnostics
import io.github.bgaurav7.edgekernel.core.runtime.SessionMetadata
import io.github.bgaurav7.edgekernel.core.runtime.SessionOptions
import io.github.bgaurav7.edgekernel.runtime.AgentThread
import io.github.bgaurav7.edgekernel.sample.data.ChatThread
import io.github.bgaurav7.edgekernel.sample.data.UserContextStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeSession : InferenceSession {
    var cancels = 0
    var closes = 0
    override val id = "s"
    override val metadata: SessionMetadata get() = error("not used")
    override fun cancel() { cancels++ }
    override fun close() { closes++ }
}

private class FakeRuntime : InferenceRuntime {
    val sessions = mutableListOf<FakeSession>()
    override val isInitialized = true
    override val diagnostics: RuntimeDiagnostics get() = error("not used")
    override fun createSession(modelPath: String, options: SessionOptions): InferenceSession =
        FakeSession().also { sessions += it }
    override fun cancelAgentScope(scopeTag: String) {}
    override fun getActiveSessionCount() = sessions.count { it.closes == 0 }
}

private class FakeStore : UserContextStore {
    var note: String? = null
    override fun save(note: String) { this.note = note }
    override fun load() = note
}

class ChatThreadTest {
    private val runtime = FakeRuntime()
    private val threads = mutableListOf<ChatThread>()
    private val repo = ChatRepositoryImpl(
        newThread = {
            ChatThread(AgentThread(runtime, "model"), Kernel.builder().build(allowMissingChatCompletion = true))
                .also { threads += it }
        },
        userContextStore = FakeStore(),
    )

    @Test
    fun `chat starts on one thread`() {
        assertEquals(1, runtime.sessions.size)
    }

    @Test
    fun `stop cancels only this thread's session and leaves it open`() {
        repo.stopGeneration()
        assertEquals(1, runtime.sessions[0].cancels)
        assertEquals(0, runtime.sessions[0].closes)
    }

    @Test
    fun `clear closes the old thread and starts a new one with empty history`() {
        threads[0].thread.history.addUserMessage("hello")

        repo.clear()

        assertEquals(1, runtime.sessions[0].closes)
        assertEquals(2, runtime.sessions.size)
        assertNotSame(threads[0], threads[1])
        assertTrue(threads[1].thread.history.messages.isEmpty())
        assertEquals(1, runtime.getActiveSessionCount())
    }

    @Test
    fun `new instructions start a new thread`() {
        repo.updateInstructions("Be brief.")
        assertEquals(1, runtime.sessions[0].closes)
        assertEquals(2, runtime.sessions.size)
    }
}
