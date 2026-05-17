package com.cortexswarm.cortexkernel

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatRole
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ConstraintType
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
        private val attributes: Map<String, String> = emptyMap(),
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
            ModelInfo(modelId = modelId ?: "test-model", attributes = attributes)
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

    // ── Advanced Inference ───────────────────────────────────────────────

    @Test
    fun `invokeJson sets JSON constraint`() {
        val connector = RecordingConnector()
        val agent = ChatCompletionAgent(kernel = kernel(connector))
        
        agent.invokeJson("Generate info")
        
        assertEquals(ConstraintType.JSON_SCHEMA, connector.lastSettings?.constrainedDecoding?.type)
        assertEquals("{}", connector.lastSettings?.constrainedDecoding?.constraint)
    }

    @Test
    fun `invokeWithSchema sets schema constraint`() {
        val connector = RecordingConnector()
        val agent = ChatCompletionAgent(kernel = kernel(connector))
        val schema = "{\"type\":\"object\"}"
        
        agent.invokeWithSchema("Generate info", schema)
        
        assertEquals(ConstraintType.JSON_SCHEMA, connector.lastSettings?.constrainedDecoding?.type)
        assertEquals(schema, connector.lastSettings?.constrainedDecoding?.constraint)
    }

    // ── Capabilities ─────────────────────────────────────────────────────

    @Test(expected = IllegalStateException::class)
    fun `validateCapabilities throws when history has images but model lacks vision`() {
        val connector = RecordingConnector(attributes = emptyMap())
        val agent = ChatCompletionAgent(kernel = kernel(connector))
        
        agent.history.addUserImage(byteArrayOf(0), "image/png")
        agent.validateCapabilities()
    }

    @Test
    fun `validateCapabilities succeeds when history has images and model supports vision`() {
        val connector = RecordingConnector(attributes = mapOf("supports_vision" to "true"))
        val agent = ChatCompletionAgent(kernel = kernel(connector))
        
        agent.history.addUserImage(byteArrayOf(0), "image/png")
        agent.validateCapabilities() // should not throw
    }
}
