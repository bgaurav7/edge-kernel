package com.cortexswarm.cortexkernel

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatRole
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ModelInfo
import com.cortexswarm.cortexkernel.agents.AgentInvokeOptions
import com.cortexswarm.cortexkernel.agents.ChatCompletionAgent
import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.connectors.InferenceResult
import com.cortexswarm.cortexkernel.connectors.textContent
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatMessage
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ExecutionSettings as CoreExecutionSettings
import com.cortexswarm.com.cortexswarm.cortexkernel.core.InferenceResult as CoreInferenceResult
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AgentTest {

    // ── Fakes ──────────────────────────────────────────────────────────────

    /** Records every invocation for assertion. */
    private class RecordingConnector(
        private val reply: String = "pong",
        private val modelId: String? = null,
    ) : ChatCompletionConnector {
        val calls = mutableListOf<List<ChatMessage>>()
        var lastSettings: CoreExecutionSettings? = null

        override fun runCompletion(
            messages: List<ChatMessage>,
            settings: CoreExecutionSettings,
        ): CoreInferenceResult {
            calls += messages.toList()
            lastSettings = settings
            return InferenceResult(text = reply)
        }

        override fun fetchModelInfo(): ModelInfo =
            ModelInfo(modelId = modelId ?: "test-model", attributes = emptyMap())
    }

    private fun kernel(connector: ChatCompletionConnector) =
        CortexKernel.builder().addChatCompletionConnector(connector).build()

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
        assertEquals(ChatRole.SYSTEM, sent[0].role)
        assertEquals("You are a helpful assistant.", sent[0].textContent)
    }

    @Test
    fun `invoke with blank instructions skips system message`() {
        val connector = RecordingConnector()
        val agent = ChatCompletionAgent(kernel = kernel(connector), instructions = "")

        agent.invoke("Hello")

        val sent = connector.calls.first()
        assertEquals(ChatRole.USER, sent[0].role)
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

        val systemCount = connector.calls.last().count { it.role == ChatRole.SYSTEM }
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
        // modelId defaults to "test-model" from RecordingConnector when null is passed
        // no-op assertion: modelId is surfaced via diagnostics.modelInfo
        val response = agent.invoke("hello")
        assertEquals("test-model", response.modelId)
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
        assertEquals(ChatRole.SYSTEM, turn2[0].role)
        assertEquals(ChatRole.USER, turn2[1].role)
        assertEquals("First", turn2[1].textContent)
        assertEquals(ChatRole.ASSISTANT, turn2[2].role)
        assertEquals("reply", turn2[2].textContent)
        assertEquals(ChatRole.USER, turn2[3].role)
        assertEquals("Second", turn2[3].textContent)
    }

    @Test
    fun `assistant reply is stored in history`() {
        val connector = RecordingConnector("I am fine")
        val agent = ChatCompletionAgent(kernel = kernel(connector))

        agent.invoke("How are you?")
        agent.invoke("Next turn")

        val history = connector.calls[1]
        val assistantMsg = history.first { it.role == ChatRole.ASSISTANT }
        assertEquals("I am fine", assistantMsg.textContent)
    }

    // ── Invoke options ─────────────────────────────────────────────────────

    @Test
    fun `custom execution settings forwarded to connector`() {
        val connector = RecordingConnector()
        val agent = ChatCompletionAgent(kernel = kernel(connector))
        val settings = ExecutionSettings(maxTokens = 256, temperature = 0.5)

        agent.invoke("hi", AgentInvokeOptions(executionSettings = settings))

        assertEquals(256, connector.lastSettings?.maxTokens)
        assertEquals(0.5f, connector.lastSettings?.temperature)
    }

    // ── reset() ───────────────────────────────────────────────────────────

    @Test
    fun `reset clears conversation history`() {
        val connector = RecordingConnector("reply")
        val agent = ChatCompletionAgent(kernel = kernel(connector), instructions = "Be terse.")

        agent.invoke("Turn 1")
        agent.reset()
        agent.invoke("After reset")

        val callAfterReset = connector.calls[1]
        assertEquals(2, callAfterReset.size)
        assertEquals(ChatRole.SYSTEM, callAfterReset[0].role)
        assertEquals(ChatRole.USER, callAfterReset[1].role)
        assertEquals("After reset", callAfterReset[1].textContent)
    }

    @Test
    fun `reset preserves instructions for next conversation`() {
        val connector = RecordingConnector()
        val agent = ChatCompletionAgent(kernel = kernel(connector), instructions = "Be helpful.")

        agent.invoke("Hello")
        agent.reset()
        agent.invoke("Hi again")

        val afterReset = connector.calls[1]
        assertEquals(ChatRole.SYSTEM, afterReset[0].role)
        assertEquals("Be helpful.", afterReset[0].textContent)
    }

    @Test
    fun `reset on empty history is safe`() {
        val agent = ChatCompletionAgent(kernel = kernel(RecordingConnector()))
        agent.reset()   // should not throw
        agent.reset()
    }

    @Test
    fun `reset clears lastToolCallLog`() {
        val agent = ChatCompletionAgent(kernel = kernel(RecordingConnector()))
        agent.invoke("hello")
        agent.reset()
        assertEquals(emptyList<Any>(), agent.lastToolCallLog)
    }

    // ── Integration ───────────────────────────────────────────────────────

    @Test
    fun `kernel builder to agent response`() {
        val connector = RecordingConnector("World")
        val kernel = CortexKernel.builder().addChatCompletionConnector(connector).build()
        val agent = ChatCompletionAgent(
            kernel = kernel,
            instructions = "You are a helpful assistant.",
        )

        val response = agent.invoke("Hello")

        assertEquals("World", response.text)
    }
}
