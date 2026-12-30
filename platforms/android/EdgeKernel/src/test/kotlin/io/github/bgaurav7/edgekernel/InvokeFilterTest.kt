package io.github.bgaurav7.edgekernel

import io.github.bgaurav7.edgekernel.agents.ChatCompletionAgent
import io.github.bgaurav7.edgekernel.agents.InvokeContext
import io.github.bgaurav7.edgekernel.agents.InvokeFilter
import io.github.bgaurav7.edgekernel.connectors.makeInferenceResult
import io.github.bgaurav7.edgekernel.testing.ScriptedChatConnector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class InvokeFilterTest {
    private val connector = ScriptedChatConnector(makeInferenceResult(text = "model answer"))

    private fun agent(vararg filters: InvokeFilter): ChatCompletionAgent {
        val builder = Kernel.builder().withChatCompletion(connector)
        filters.forEach { builder.withInvokeFilter(it) }
        return ChatCompletionAgent(builder.build())
    }

    @Test
    fun `a filter can rewrite the prompt the model sees`() {
        val agent = agent(InvokeFilter { ctx, next -> next(InvokeContext("[safe] " + ctx.prompt, ctx.options)) })

        agent.invoke("hello")

        assertEquals("[safe] hello", agent.history.messages.last { it.role.name == "USER" }.parts.first().text)
    }

    @Test
    fun `a filter that does not call next blocks the model and the history`() {
        val agent = agent(InvokeFilter { _, _ -> InvokeFilter.blocked("not allowed") })

        val response = agent.invoke("hello")

        assertEquals("not allowed", response.text)
        assertEquals(0, connector.callCount)
        assertTrue(agent.history.messages.isEmpty())
    }

    @Test
    fun `a filter that throws stops the invoke before the model`() {
        val agent = agent(InvokeFilter { _, _ -> error("policy crashed") })

        assertThrows(IllegalStateException::class.java) { agent.invoke("hello") }
        assertEquals(0, connector.callCount)
    }

    @Test
    fun `the first filter is the outermost and sees the final answer`() {
        val seen = mutableListOf<String>()
        fun named(n: String) = InvokeFilter { ctx, next -> seen += "$n before"; next(ctx).also { seen += "$n after" } }

        val response = agent(named("a"), named("b")).invoke("hi")

        assertEquals(listOf("a before", "b before", "b after", "a after"), seen)
        assertEquals("model answer", response.text)
    }

    @Test
    fun `calling next a second time in one filter throws`() {
        val agent = agent(InvokeFilter { ctx, next -> next(ctx).also { next(ctx) } })

        assertThrows(IllegalStateException::class.java) { agent.invoke("hello") }
    }

    @Test
    fun `streaming refuses a kernel with invoke filters`() {
        val agent = agent(InvokeFilter { _, _ -> InvokeFilter.blocked("no") })

        assertThrows(IllegalStateException::class.java) { agent.invokeStreaming("hi") }
        assertTrue(agent.history.messages.isEmpty())
    }
}
