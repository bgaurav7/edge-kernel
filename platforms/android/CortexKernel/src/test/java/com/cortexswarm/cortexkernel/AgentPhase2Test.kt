package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.agents.AgentInvokeOptions
import com.cortexswarm.cortexkernel.agents.ChatCompletionAgent
import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.ChatMessageContent
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.history.AuthorRole
import com.cortexswarm.cortexkernel.history.ChatMessage
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AgentPhase2Test {

    // ── Fakes ──────────────────────────────────────────────────────────────

    /** Records every invocation for assertion. */
    private class RecordingConnector(
        private val reply: String = "pong",
        private val modelId: String? = null,
    ) : ChatCompletionConnector {
        val calls = mutableListOf<List<ChatMessage>>()
        var lastSettings: ExecutionSettings? = null

        override fun runCompletion(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ): List<ChatMessageContent> {
            calls += messages.toList()
            lastSettings = settings
            return listOf(ChatMessageContent(reply, modelId))
        }
    }

    private fun kernel(connector: ChatCompletionConnector) =
        CortexKernel.builder().addConnector(connector).build()

    // ── System instructions ────────────────────────────────────────────────

    @Test
    fun `invoke inserts system instruction as first message`() {
        val connector = RecordingConnector()
        val agent = ChatCompletionAgent(
            kernel = kernel(connector),
            instructions = "You are a helpful assistant.",
        )

        agent.invoke("Hello")

        val sent = connector.calls.first()
        assertEquals(AuthorRole.System, sent[0].role)
        assertEquals("You are a helpful assistant.", sent[0].content)
    }

    @Test
    fun `invoke with blank instructions skips system message`() {
        val connector = RecordingConnector()
        val agent = ChatCompletionAgent(kernel = kernel(connector), instructions = "")

        agent.invoke("Hello")

        val sent = connector.calls.first()
        assertEquals(AuthorRole.User, sent[0].role)
    }

    @Test
    fun `system instruction inserted only once across multiple turns`() {
        val connector = RecordingConnector()
        val agent = ChatCompletionAgent(
            kernel = kernel(connector),
            instructions = "Be concise.",
        )

        agent.invoke("Turn 1")
        agent.invoke("Turn 2")

        val systemCount = connector.calls.last().count { it.role == AuthorRole.System }
        assertEquals(1, systemCount)
    }

    // ── Response mapping ──────────────────────────────────────────────────

    @Test
    fun `invoke returns connector reply as response text`() {
        val agent = ChatCompletionAgent(kernel = kernel(RecordingConnector("hello back")))
        val response = agent.invoke("hi")
        assertEquals("hello back", response.text)
    }

    @Test
    fun `invoke propagates modelId from connector`() {
        val agent = ChatCompletionAgent(
            kernel = kernel(RecordingConnector("ok", modelId = "gemma-3n")),
        )
        val response = agent.invoke("hello")
        assertEquals("gemma-3n", response.modelId)
    }

    @Test
    fun `invoke with no modelId returns null`() {
        val agent = ChatCompletionAgent(kernel = kernel(RecordingConnector("ok", modelId = null)))
        assertNull(agent.invoke("hello").modelId)
    }

    // ── Multi-turn history ────────────────────────────────────────────────

    @Test
    fun `history grows correctly across turns`() {
        val connector = RecordingConnector("reply")
        val agent = ChatCompletionAgent(
            kernel = kernel(connector),
            instructions = "Be terse.",
        )

        agent.invoke("First")
        agent.invoke("Second")

        // turn 2 payload: [system, user1, assistant1, user2]
        val turn2 = connector.calls[1]
        assertEquals(4, turn2.size)
        assertEquals(AuthorRole.System, turn2[0].role)
        assertEquals(AuthorRole.User, turn2[1].role)
        assertEquals("First", turn2[1].content)
        assertEquals(AuthorRole.Assistant, turn2[2].role)
        assertEquals("reply", turn2[2].content)
        assertEquals(AuthorRole.User, turn2[3].role)
        assertEquals("Second", turn2[3].content)
    }

    @Test
    fun `assistant reply is stored in history`() {
        val connector = RecordingConnector("I am fine")
        val agent = ChatCompletionAgent(kernel = kernel(connector))

        agent.invoke("How are you?")
        agent.invoke("Next turn")

        val history = connector.calls[1]
        val assistantMsg = history.first { it.role == AuthorRole.Assistant }
        assertEquals("I am fine", assistantMsg.content)
    }

    // ── Invoke options ─────────────────────────────────────────────────────

    @Test
    fun `custom execution settings forwarded to connector`() {
        val connector = RecordingConnector()
        val agent = ChatCompletionAgent(kernel = kernel(connector))
        val settings = ExecutionSettings(maxTokens = 256, temperature = 0.5)

        agent.invoke("hi", AgentInvokeOptions(executionSettings = settings))

        assertEquals(256, connector.lastSettings?.maxTokens)
        assertEquals(0.5, connector.lastSettings?.temperature)
    }

    // ── Full Phase 2 flow ─────────────────────────────────────────────────

    @Test
    fun `full Phase 2 flow — kernel builder to agent response`() {
        val connector = RecordingConnector("World")
        val kernel = CortexKernel.builder().addConnector(connector).build()
        val agent = ChatCompletionAgent(
            kernel = kernel,
            instructions = "You are a helpful assistant.",
        )

        val response = agent.invoke("Hello")

        assertEquals("World", response.text)
    }
}
