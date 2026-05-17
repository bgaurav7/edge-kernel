package com.cortexswarm.cortexkernel

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatCompletionConnector
import com.cortexswarm.com.cortexswarm.cortexkernel.core.StreamingListener
import com.cortexswarm.cortexkernel.connectors.*
import com.cortexswarm.cortexkernel.history.ChatHistory
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.kernel.KernelFactory
import com.cortexswarm.cortexkernel.kernel.ServiceNotFoundException
import com.cortexswarm.cortexkernel.kernel.ServiceRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class KernelTest {

    private val fakeConnector = object : ChatCompletionConnector {
        override fun runCompletion(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ): InferenceResult = InferenceResult("pong", FinishReason.STOP, emptyList(), emptyMap())

        override fun runCompletionStreaming(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
            listener: StreamingListener
        ) {
            listener.onChunk(StreamChunk("pong", 0, emptyMap()).apply { finishReason = FinishReason.STOP })
            listener.onComplete(null)
        }

        override fun fetchModelInfo(): ModelInfo =
            ModelInfo("test", attributes = emptyMap())

        override fun fetchModelId(): String = "test"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
    }

    // ── ServiceRegistry ────────────────────────────────────────────────────

    @Test
    fun `register and getRequired returns same instance`() {
        val registry = ServiceRegistry()
        registry.register<ChatCompletionConnector>(fakeConnector)
        assertSame(fakeConnector, registry.getRequired<ChatCompletionConnector>())
    }

    @Test
    fun `getOrNull returns null for unregistered service`() {
        assertNull(ServiceRegistry().getOrNull<ChatCompletionConnector>())
    }

    @Test(expected = ServiceNotFoundException::class)
    fun `getRequired throws ServiceNotFoundException for missing service`() {
        ServiceRegistry().getRequired<ChatCompletionConnector>()
    }

    @Test
    fun `multiple services coexist by id`() {
        val registry = ServiceRegistry()
        val primary = fakeConnector
        val fallback = object : ChatCompletionConnector {
            override fun runCompletion(messages: List<ChatMessage>, settings: ExecutionSettings) =
                InferenceResult("fallback", FinishReason.STOP, emptyList(), emptyMap())
            override fun runCompletionStreaming(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
                listener: StreamingListener
            ) {
                listener.onChunk(StreamChunk("fallback", 0, emptyMap()).apply { finishReason = FinishReason.STOP })
                listener.onComplete(null)
            }
            override fun fetchModelInfo(): ModelInfo = ModelInfo("fallback", attributes = emptyMap())
            override fun fetchModelId(): String = "fallback"
            override fun fetchAttributes(): Map<String, String> = emptyMap()
        }
        registry.register<ChatCompletionConnector>(primary, id = "primary")
        registry.register<ChatCompletionConnector>(fallback, id = "fallback")
        assertSame(primary, registry.getRequired<ChatCompletionConnector>("primary"))
        assertSame(fallback, registry.getRequired<ChatCompletionConnector>("fallback"))
    }

    @Test
    fun `getAll returns all registered instances of a type`() {
        val registry = ServiceRegistry()
        val a = fakeConnector
        val b = object : ChatCompletionConnector {
            override fun runCompletion(messages: List<ChatMessage>, settings: ExecutionSettings) =
                InferenceResult("b", FinishReason.STOP, emptyList(), emptyMap())
            override fun runCompletionStreaming(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
                listener: StreamingListener
            ) {
                listener.onChunk(StreamChunk("b", 0, emptyMap()).apply { finishReason = FinishReason.STOP })
                listener.onComplete(null)
            }
            override fun fetchModelInfo(): ModelInfo = ModelInfo("b", attributes = emptyMap())
            override fun fetchModelId(): String = "b"
            override fun fetchAttributes(): Map<String, String> = emptyMap()
        }
        registry.register<ChatCompletionConnector>(a, id = "a")
        registry.register<ChatCompletionConnector>(b, id = "b")
        val all = registry.getAll<ChatCompletionConnector>()
        assertEquals(2, all.size)
        assertTrue(all.containsAll(listOf(a, b)))
    }

    // ── KernelBuilder / CortexKernel ───────────────────────────────────────

    @Test
    fun `withChatCompletion registers connector retrievable via getRequiredService`() {
        val kernel = CortexKernel.builder().withChatCompletion(fakeConnector).build()
        assertSame(fakeConnector, kernel.getRequiredService<ChatCompletionConnector>())
    }

    @Test
    fun `getService returns null when no connector registered`() {
        val kernel = CortexKernel.builder().build()
        assertNull(kernel.getService<ChatCompletionConnector>())
    }

    @Test
    fun `KernelFactory createWithConnector produces usable kernel`() {
        val kernel = KernelFactory.createWithConnector(fakeConnector)
        assertNotNull(kernel.getRequiredService<ChatCompletionConnector>())
    }

    @Test
    fun `builder wires connector`() {
        val kernel = CortexKernel.builder()
            .withChatCompletion(fakeConnector)
            .build()
        assertSame(fakeConnector, kernel.getRequiredService<ChatCompletionConnector>())
    }

    // ── End-to-end ─────────────────────────────────────────────────────────

    @Test
    fun `connector completion flow returns response`() {
        val kernel = CortexKernel.builder().withChatCompletion(fakeConnector).build()
        val history = ChatHistory()
        history.addUserMessage("Hello")

        val chat = kernel.getRequiredService<ChatCompletionConnector>()
        val result = chat.runCompletion(history.messages, defaultExecutionSettings())

        assertEquals("pong", result.text)
    }
}
