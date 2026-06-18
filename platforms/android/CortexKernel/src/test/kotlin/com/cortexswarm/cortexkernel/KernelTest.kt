package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.StreamingListener
import com.cortexswarm.cortexkernel.connectors.*
import com.cortexswarm.cortexkernel.history.ChatHistory
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.kernel.KernelConfigurationException
import com.cortexswarm.cortexkernel.kernel.KernelFactory
import com.cortexswarm.cortexkernel.kernel.ServiceNotFoundException
import com.cortexswarm.cortexkernel.kernel.ServiceRegistry
import com.cortexswarm.cortexkernel.plugins.Plugin
import com.cortexswarm.cortexkernel.plugins.kernelFunction
import com.cortexswarm.cortexkernel.plugins.FunctionResult
import com.cortexswarm.cortexkernel.testing.StubChatCompletionConnector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class KernelTest {

    private val fakeConnector = object : StubChatCompletionConnector() {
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
        override fun cancel() {}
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
        val fallback = object : StubChatCompletionConnector() {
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
            override fun cancel() {}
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
        val b = object : StubChatCompletionConnector() {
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
            override fun cancel() {}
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
        val kernel = CortexKernel.builder().build(allowMissingChatCompletion = true)
        assertNull(kernel.getService<ChatCompletionConnector>())
    }

    @Test(expected = KernelConfigurationException::class)
    fun `build fails without ChatCompletionConnector`() {
        CortexKernel.builder().build()
    }

    @Test(expected = KernelConfigurationException::class)
    fun `duplicate plugin name fails at build`() {
        val plugin = Plugin.builder("Echo")
            .addFunction(kernelFunction("echo") { FunctionResult.Success("ok") })
            .build()
        CortexKernel.builder()
            .withChatCompletion(fakeConnector)
            .withPlugin(plugin)
            .withPlugin(plugin)
            .build()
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
