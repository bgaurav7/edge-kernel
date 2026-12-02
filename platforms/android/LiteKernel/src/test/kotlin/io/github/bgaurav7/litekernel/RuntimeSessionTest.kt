package io.github.bgaurav7.litekernel

import io.github.bgaurav7.litekernel.core.runtime.ExecutionPriority
import io.github.bgaurav7.litekernel.core.runtime.InferenceRuntime
import io.github.bgaurav7.litekernel.core.runtime.InferenceSession
import io.github.bgaurav7.litekernel.core.runtime.RuntimeDiagnostics
import io.github.bgaurav7.litekernel.core.runtime.SessionMetadata
import io.github.bgaurav7.litekernel.core.runtime.SessionOptions
import io.github.bgaurav7.litekernel.runtime.SessionHandle
import io.github.bgaurav7.litekernel.runtime.createSession
import io.github.bgaurav7.litekernel.runtime.sessionOptions
import io.github.bgaurav7.litekernel.runtime.withSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

private class FakeSession : InferenceSession {
    var closes = 0
    override val id: String = "fake"
    override val metadata: SessionMetadata get() = error("not used")
    override fun cancel() {}
    override fun close() { closes++ }
}

private class FakeRuntime : InferenceRuntime {
    val sessions = mutableListOf<FakeSession>()
    val modelPaths = mutableListOf<String>()
    val options = mutableListOf<SessionOptions>()

    override val isInitialized: Boolean = true
    override val diagnostics: RuntimeDiagnostics get() = error("not used")
    override fun createSession(modelPath: String, options: SessionOptions): InferenceSession {
        modelPaths += modelPath
        this.options += options
        return FakeSession().also { sessions += it }
    }
    override fun cancelAgentScope(scopeTag: String) {}
    override fun getActiveSessionCount(): Int = 0
}

class RuntimeSessionTest {

    @Test
    fun `withSession closes the session when the block returns`() {
        val runtime = FakeRuntime()

        val value = runtime.withSession("model") { 7 }

        assertEquals(7, value)
        assertEquals(1, runtime.sessions.single().closes)
    }

    @Test
    fun `withSession closes the session when the block throws`() {
        val runtime = FakeRuntime()

        assertThrows(IllegalStateException::class.java) {
            runtime.withSession("model") { error("body failed") }
        }

        assertEquals(1, runtime.sessions.single().closes)
    }

    @Test
    fun `createSession without options asks for an interactive session`() {
        val runtime = FakeRuntime()

        runtime.createSession("model")

        assertEquals(listOf("model"), runtime.modelPaths)
        assertEquals(ExecutionPriority.INTERACTIVE, runtime.options.single().priority)
        assertEquals(false, runtime.options.single().backgroundExecution)
    }

    @Test
    fun `sessionOptions sets every field`() {
        val options = sessionOptions(
            priority = ExecutionPriority.BACKGROUND,
            tag = "tag",
            backgroundExecution = true,
            agentScopeTag = "agent",
        )

        assertEquals(ExecutionPriority.BACKGROUND, options.priority)
        assertEquals("tag", options.tag)
        assertEquals(true, options.backgroundExecution)
        assertEquals("agent", options.agentScopeTag)
    }

    @Test
    fun `withSession passes every option field to createSession`() {
        val runtime = FakeRuntime()

        val value = runtime.withSession(
            "m",
            sessionOptions(
                priority = ExecutionPriority.BACKGROUND,
                tag = "t",
                backgroundExecution = true,
                agentScopeTag = "a",
            )
        ) { 7 }

        assertEquals(7, value)
        assertEquals(listOf("m"), runtime.modelPaths)
        val captured = runtime.options.single()
        assertEquals(ExecutionPriority.BACKGROUND, captured.priority)
        assertEquals("t", captured.tag)
        assertEquals(true, captured.backgroundExecution)
        assertEquals("a", captured.agentScopeTag)
        assertEquals(1, runtime.sessions.single().closes)
    }

    @Test
    fun `SessionHandle close twice closes the fake session exactly once`() {
        val session = FakeSession()

        val handle = SessionHandle(session)
        handle.close()
        handle.close()

        assertEquals(1, session.closes)
    }
}
