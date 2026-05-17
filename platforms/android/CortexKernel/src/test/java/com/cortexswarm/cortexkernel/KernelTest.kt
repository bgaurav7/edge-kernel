package com.cortexswarm.cortexkernel

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatMessage
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ModelInfo
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ExecutionSettings as CoreExecutionSettings
import com.cortexswarm.com.cortexswarm.cortexkernel.core.InferenceResult as CoreInferenceResult
import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.connectors.InferenceResult
import com.cortexswarm.cortexkernel.history.ChatHistory
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.kernel.Kernel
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
            settings: CoreExecutionSettings,
        ): CoreInferenceResult = InferenceResult(text = "pong")

        override fun fetchModelInfo(): ModelInfo =
            ModelInfo("test", attributes = emptyMap())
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
            override fun runCompletion(messages: List<ChatMessage>, settings: CoreExecutionSettings) =
                InferenceResult(text = "fallback")
            override fun fetchModelInfo(): ModelInfo = ModelInfo("fallback", attributes = emptyMap())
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
            override fun runCompletion(messages: List<ChatMessage>, settings: CoreExecutionSettings) =
                InferenceResult(text = "b")
            override fun fetchModelInfo(): ModelInfo = ModelInfo("b", attributes = emptyMap())
        }
        registry.register<ChatCompletionConnector>(a, id = "a")
        registry.register<ChatCompletionConnector>(b, id = "b")
        val all = registry.getAll<ChatCompletionConnector>()
        assertEquals(2, all.size)
        assertTrue(all.containsAll(listOf(a, b)))
    }

    // ── KernelBuilder / CortexKernel ───────────────────────────────────────

    @Test
    fun `addChatCompletionConnector registers connector retrievable via getRequiredService`() {
        val kernel = CortexKernel.builder().addChatCompletionConnector(fakeConnector).build()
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
    fun `Kernel DSL shorthand wires connector`() {
        val kernel = Kernel { addChatCompletionConnector(fakeConnector) }
        assertSame(fakeConnector, kernel.getRequiredService<ChatCompletionConnector>())
    }

    // ── End-to-end ─────────────────────────────────────────────────────────

    @Test
    fun `connector completion flow returns response`() {
        val kernel = CortexKernel.builder().addChatCompletionConnector(fakeConnector).build()
        val history = ChatHistory()
        history.addUserMessage("Hello")

        val chat = kernel.getRequiredService<ChatCompletionConnector>()
        val result = chat.runCompletion(history.messages, ExecutionSettings())

        assertEquals("pong", result.text)
    }
}
