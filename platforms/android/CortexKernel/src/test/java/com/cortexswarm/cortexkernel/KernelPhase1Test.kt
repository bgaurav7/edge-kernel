package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.ChatMessageContent
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.history.AuthorRole
import com.cortexswarm.cortexkernel.history.ChatHistory
import com.cortexswarm.cortexkernel.history.ChatMessage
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

class KernelPhase1Test {

    private val fakeConnector = object : ChatCompletionConnector {
        override fun runCompletion(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ): List<ChatMessageContent> = listOf(ChatMessageContent("pong"))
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
                listOf(ChatMessageContent("fallback"))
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
                listOf(ChatMessageContent("b"))
        }
        registry.register<ChatCompletionConnector>(a, id = "a")
        registry.register<ChatCompletionConnector>(b, id = "b")
        val all = registry.getAll<ChatCompletionConnector>()
        assertEquals(2, all.size)
        assertTrue(all.containsAll(listOf(a, b)))
    }

    // ── KernelBuilder / CortexKernel ───────────────────────────────────────

    @Test
    fun `addConnector registers connector retrievable via getRequiredService`() {
        val kernel = CortexKernel.builder().addConnector(fakeConnector).build()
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

    // ── ChatHistory ────────────────────────────────────────────────────────

    @Test
    fun `ChatHistory starts empty`() {
        assertTrue(ChatHistory().messages.isEmpty())
    }

    @Test
    fun `ChatHistory appends messages in insertion order`() {
        val history = ChatHistory()
        history.addSystemMessage("sys")
        history.addUserMessage("hello")
        history.addAssistantMessage("hi")
        assertEquals(3, history.messages.size)
        assertEquals(AuthorRole.System, history.messages[0].role)
        assertEquals(AuthorRole.User, history.messages[1].role)
        assertEquals(AuthorRole.Assistant, history.messages[2].role)
    }

    @Test
    fun `ChatHistory message content is preserved`() {
        val history = ChatHistory()
        history.addUserMessage("ping")
        assertEquals("ping", history.messages[0].content)
    }

    // ── End-to-end ─────────────────────────────────────────────────────────

    @Test
    fun `full Phase 1 flow returns response`() {
        val kernel = CortexKernel.builder().addConnector(fakeConnector).build()
        val history = ChatHistory()
        history.addUserMessage("Hello")

        val chat = kernel.getRequiredService<ChatCompletionConnector>()
        val result = chat.runCompletion(history.messages, ExecutionSettings())

        assertEquals(1, result.size)
        assertEquals("pong", result[0].content)
    }
}
