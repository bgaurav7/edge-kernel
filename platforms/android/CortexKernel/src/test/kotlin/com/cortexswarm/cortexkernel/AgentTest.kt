package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.connectors.*
import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.StreamingListener
import com.cortexswarm.cortexkernel.agents.AgentInvokeOptions
import com.cortexswarm.cortexkernel.agents.ChatCompletionAgent
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.templates.KernelPromptTemplate
import com.cortexswarm.cortexkernel.testing.StubChatCompletionConnector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentTest {

    // ── Fakes ──────────────────────────────────────────────────────────────

    /** Records every invocation for assertion. */
    private class RecordingConnector(
        private val reply: String = "pong",
        private val modelId: String? = null,
        private val attributes: Map<String, String> = emptyMap(),
    ) : StubChatCompletionConnector() {
        val calls = mutableListOf<List<ChatMessage>>()
        var lastSettings: ExecutionSettings? = null

        override fun runCompletion(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ): InferenceResult {
            calls += messages.toList()
            lastSettings = settings
            return InferenceResult(reply, FinishReason.STOP, emptyList(), emptyMap())
        }

        override fun runCompletionStreaming(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
            listener: StreamingListener
        ) {
            listener.onChunk(StreamChunk(reply, 0, emptyMap()).apply { finishReason = FinishReason.STOP })
            listener.onComplete(null)
        }

        override fun fetchModelInfo(): ModelInfo =
            ModelInfo(modelId ?: "test-model", attributes)

        override fun fetchModelId(): String = modelId ?: "test-model"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
        override fun cancel() {}
    }

    private fun kernel(connector: ChatCompletionConnector) =
        CortexKernel.builder().withChatCompletion(connector).build()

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
        val settings = defaultExecutionSettings()
        settings.maxTokens = 256
        settings.temperature = 0.5f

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
        val connector = RecordingConnector(
            attributes = mapOf(MetadataKeys.SUPPORTS_VISION to MetadataValues.VALUE_TRUE),
        )
        val agent = ChatCompletionAgent(kernel = kernel(connector))
        
        agent.history.addUserImage(byteArrayOf(0), "image/png")
        agent.validateCapabilities() // should not throw
    }

    @Test(expected = IllegalStateException::class)
    fun `validateCapabilities throws when history has audio but model lacks audio`() {
        val connector = RecordingConnector(attributes = emptyMap())
        val agent = ChatCompletionAgent(kernel = kernel(connector))
        agent.history.addUserAudio(byteArrayOf(1, 2, 3))
        agent.validateCapabilities()
    }

    @Test
    fun `validateCapabilities succeeds when history has audio and model supports audio`() {
        val connector = RecordingConnector(
            attributes = mapOf(MetadataKeys.SUPPORTS_AUDIO to MetadataValues.VALUE_TRUE),
        )
        val agent = ChatCompletionAgent(kernel = kernel(connector))
        agent.history.addUserAudio(byteArrayOf(1, 2, 3))
        agent.validateCapabilities()
    }

    // ── reset() ──────────────────────────────────────────────────────────

    @Test
    fun `reset clears conversation history`() {
        val connector = RecordingConnector(reply = "reply")
        val agent = ChatCompletionAgent(kernel = kernel(connector), instructions = "Be terse.")
        agent.invoke("Turn 1")
        agent.reset()
        agent.invoke("After reset")
        val afterReset = connector.calls[1]
        assertEquals(2, afterReset.size)
        assertEquals(ChatRole.SYSTEM, afterReset[0].role)
        assertEquals(ChatRole.USER, afterReset[1].role)
    }

    @Test
    fun `reset clears lastToolCallLog`() {
        val connector = RecordingConnector()
        val agent = ChatCompletionAgent(kernel = kernel(connector))
        agent.invoke("hello")
        agent.reset()
        assertTrue(agent.lastToolCallLog.isEmpty())
    }

    @Test
    fun `invoke with template renders variables`() {
        val connector = RecordingConnector(reply = "ok")
        val agent = ChatCompletionAgent(kernel = kernel(connector))
        val template = KernelPromptTemplate("t", "Say {{word}}")
        agent.invoke(template, mapOf("word" to "hi"))
        val userMessage = connector.calls.last().last { it.role == ChatRole.USER }
        assertTrue(userMessage.parts.any { it.text?.contains("hi") == true })
    }
}
