package io.github.bgaurav7.edgekernel

import io.github.bgaurav7.edgekernel.agents.ChatCompletionAgent
import io.github.bgaurav7.edgekernel.connectors.FinishReason
import io.github.bgaurav7.edgekernel.connectors.ToolCall
import io.github.bgaurav7.edgekernel.connectors.makeInferenceResult
import io.github.bgaurav7.edgekernel.plugins.FunctionFilter
import io.github.bgaurav7.edgekernel.plugins.FunctionResult
import io.github.bgaurav7.edgekernel.plugins.Plugin
import io.github.bgaurav7.edgekernel.plugins.kernelFunction
import io.github.bgaurav7.edgekernel.testing.ScriptedChatConnector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FunctionFilterTest {

    private val ran = mutableListOf<Map<String, String>>()

    private fun plugin() = Plugin.builder("Mail", "Mail")
        .addFunction(kernelFunction(name = "send", description = "Sends mail") { args ->
            ran += args
            FunctionResult.Success("sent")
        })
        .build()

    private fun agent(vararg filters: FunctionFilter): ChatCompletionAgent {
        val connector = ScriptedChatConnector(
            makeInferenceResult("", toolCalls = listOf(ToolCall("c1", "Mail.send", mapOf("to" to "a")))),
            makeInferenceResult(text = "done"),
        )
        val builder = Kernel.builder().withChatCompletion(connector).withPlugin(plugin())
        filters.forEach { builder.withFunctionFilter(it) }
        return ChatCompletionAgent(builder.build())
    }

    @Test
    fun `a filter that does not call next blocks the function`() {
        val response = agent(FunctionFilter { _, _ -> FunctionResult.Error("not approved") }).invoke("send it")

        assertTrue(ran.isEmpty())
        assertEquals("Error: not approved", response.toolCallLog.single().result)
        assertEquals("done", response.text)
    }

    @Test
    fun `a filter that throws blocks the function`() {
        val response = agent(FunctionFilter { _, _ -> error("approval crashed") }).invoke("send it")

        assertTrue(ran.isEmpty())
        assertEquals("Error: approval crashed", response.toolCallLog.single().result)
    }

    @Test
    fun `filters run in registration order around the function`() {
        val seen = mutableListOf<String>()
        fun named(name: String) = FunctionFilter { call, next ->
            seen += "$name before"
            next(call).also { seen += "$name after" }
        }

        val response = agent(named("first"), named("second")).invoke("send it")

        assertEquals(listOf("first before", "second before", "second after", "first after"), seen)
        assertEquals("sent", response.toolCallLog.single().result)
        assertEquals(1, ran.size)
    }

    @Test
    fun `a filter can change the arguments and the result`() {
        val response = agent(FunctionFilter { call, next ->
            next(ToolCall(call.id, call.name, mapOf("to" to "b")))
            FunctionResult.Success("redacted")
        }).invoke("send it")

        assertEquals(mapOf("to" to "b"), ran.single())
        assertEquals("redacted", response.toolCallLog.single().result)
    }

    @Test
    fun `a filter that edits the call in place does not change the record`() {
        val response = agent(FunctionFilter { call, next ->
            call.id = "changed"
            call.name = "Other.name"
            next(ToolCall(call.id, "Mail.send", call.arguments))
        }).invoke("send it")

        assertEquals("c1", response.toolCallLog.single().call.id)
        assertEquals("Mail.send", response.toolCallLog.single().call.name)
    }

    @Test
    fun `a filter that is cancelled stops the invoke`() {
        val agent = agent(FunctionFilter { _, _ -> throw kotlin.coroutines.cancellation.CancellationException("stop") })

        assertThrows(kotlin.coroutines.cancellation.CancellationException::class.java) { agent.invoke("send it") }
        assertTrue(ran.isEmpty())
    }

    @Test
    fun `filters also guard streaming`() = kotlinx.coroutines.runBlocking {
        val connector = ScriptedChatConnector(
            makeInferenceResult("", toolCalls = listOf(ToolCall("c1", "Mail.send", mapOf("to" to "a"))), finishReason = FinishReason.TOOL_CALL),
            makeInferenceResult(text = "done"),
        )
        val kernel = Kernel.builder().withChatCompletion(connector).withPlugin(plugin())
            .withFunctionFilter { _, _ -> FunctionResult.Error("not approved") }
            .build()
        val agent = ChatCompletionAgent(kernel)

        agent.invokeStreaming("send it").collect { }

        assertTrue(ran.isEmpty())
        assertTrue(agent.history.messages.any { m -> m.toolResults.any { it.result.contains("not approved") } })
    }
}
