package io.github.bgaurav7.edgekernel

import io.github.bgaurav7.edgekernel.connectors.ChatMessage
import io.github.bgaurav7.edgekernel.connectors.ExecutionSettings
import io.github.bgaurav7.edgekernel.connectors.FinishReason
import io.github.bgaurav7.edgekernel.connectors.InferenceResult
import io.github.bgaurav7.edgekernel.connectors.StreamChunk
import io.github.bgaurav7.edgekernel.connectors.StreamingListener
import io.github.bgaurav7.edgekernel.connectors.TokenUsage
import io.github.bgaurav7.edgekernel.connectors.ToolCall
import io.github.bgaurav7.edgekernel.connectors.defaultExecutionSettings
import io.github.bgaurav7.edgekernel.connectors.makeInferenceResult
import io.github.bgaurav7.edgekernel.testing.CountingScriptedChatConnector
import io.github.bgaurav7.edgekernel.testing.ScriptedChatConnector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptedConnectorTest {

    private class RecordingListener : StreamingListener {
        val chunks = mutableListOf<StreamChunk>()
        var completeCount = 0
        var lastUsage: TokenUsage? = null
        val errors = mutableListOf<String>()

        override fun onChunk(chunk: StreamChunk) {
            chunks.add(chunk)
        }

        override fun onComplete(usage: TokenUsage?) {
            completeCount++
            lastUsage = usage
        }

        override fun onError(message: String) {
            errors.add(message)
        }
    }

    private fun settings(): ExecutionSettings = defaultExecutionSettings()

    private fun messages(): List<ChatMessage> = emptyList()

    private fun stream(connector: ScriptedChatConnector): RecordingListener {
        val listener = RecordingListener()
        connector.runCompletionStreaming(messages(), settings(), listener)
        return listener
    }

    private fun streamCounting(connector: CountingScriptedChatConnector): RecordingListener {
        val listener = RecordingListener()
        connector.runCompletionStreaming(messages(), settings(), listener)
        return listener
    }

    // ── 1. Over-consumption: blocking repeats the last turn ──

    @Test
    fun `scripted blocking repeats last turn once script is used up`() {
        val connector = ScriptedChatConnector(
            makeInferenceResult(text = "first"),
            makeInferenceResult(text = "second"),
        )
        assertEquals("first", connector.runCompletion(messages(), settings()).text)
        assertEquals("second", connector.runCompletion(messages(), settings()).text)
        assertEquals("second", connector.runCompletion(messages(), settings()).text)
        assertEquals(3, connector.callCount)
    }

    @Test
    fun `scripted streaming repeats last turn once script is used up`() {
        val connector = ScriptedChatConnector(
            makeInferenceResult(text = "first"),
            makeInferenceResult(text = "second"),
        )
        assertEquals("first", stream(connector).chunks.first().text)
        assertEquals("second", stream(connector).chunks.first().text)
        assertEquals("second", stream(connector).chunks.first().text)
    }

    @Test
    fun `scripted blocking and streaming share script position`() {
        val connector = ScriptedChatConnector(
            makeInferenceResult(text = "first"),
            makeInferenceResult(text = "second"),
        )
        assertEquals("first", connector.runCompletion(messages(), settings()).text)
        assertEquals("second", stream(connector).chunks.first().text)
    }

    @Test
    fun `counting blocking advances through the script`() {
        val connector = CountingScriptedChatConnector(
            makeInferenceResult(text = "a"),
            makeInferenceResult(text = "b"),
        )
        assertEquals("a", connector.runCompletion(messages(), settings()).text)
        assertEquals("b", connector.runCompletion(messages(), settings()).text)
        assertEquals("b", connector.runCompletion(messages(), settings()).text)
        assertEquals(3, connector.completionCallCount)
        assertEquals(0, connector.streamingCallCount)
    }

    @Test
    fun `counting streaming advances and counts separately from blocking`() {
        val connector = CountingScriptedChatConnector(
            makeInferenceResult(text = "a"),
            makeInferenceResult(text = "b"),
        )
        assertEquals("a", connector.runCompletion(messages(), settings()).text)
        assertEquals("b", streamCounting(connector).chunks.first().text)
        assertEquals("b", streamCounting(connector).chunks.first().text)
        assertEquals(1, connector.completionCallCount)
        assertEquals(2, connector.streamingCallCount)
    }

    // ── 1b. Empty script ──

    @Test
    fun `scripted blocking with empty script returns empty STOP result`() {
        val connector = ScriptedChatConnector()
        val result: InferenceResult = connector.runCompletion(messages(), settings())
        assertEquals("", result.text)
        assertEquals(FinishReason.STOP, result.finishReason)
        assertTrue(result.toolCalls.isEmpty())
    }

    @Test
    fun `scripted streaming with empty script emits only the final chunk`() {
        val listener = stream(ScriptedChatConnector())
        assertEquals(1, listener.chunks.size)
        assertEquals(FinishReason.STOP, listener.chunks[0].finishReason)
        assertEquals(1, listener.completeCount)
        assertTrue(listener.errors.isEmpty())
    }

    @Test
    fun `counting blocking with empty script returns empty STOP result`() {
        val result = CountingScriptedChatConnector().runCompletion(messages(), settings())
        assertEquals("", result.text)
        assertEquals(FinishReason.STOP, result.finishReason)
    }

    @Test
    fun `counting streaming with empty script emits only the final chunk`() {
        val listener = streamCounting(CountingScriptedChatConnector())
        assertEquals(1, listener.chunks.size)
        assertEquals(FinishReason.STOP, listener.chunks[0].finishReason)
        assertEquals(1, listener.completeCount)
    }

    // ── 3. Tool-call argument escaping ──

    @Test
    fun `scripted streaming escapes tool-call arguments as JSON`() {
        val connector = ScriptedChatConnector(
            makeInferenceResult(
                text = "",
                finishReason = FinishReason.TOOL_CALL,
                toolCalls = listOf(ToolCall("c1", "fn", mapOf("q" to "a\"b\\c\nd"))),
            ),
        )
        val listener = stream(connector)
        val deltas = listener.chunks.mapNotNull { it.toolCallChunk?.argumentsDelta }
        assertEquals(listOf("{\"q\":\"a\\\"b\\\\c\\nd\"}"), deltas)
        assertEquals(FinishReason.TOOL_CALL, listener.chunks.last().finishReason)
    }

    @Test
    fun `counting streaming escapes tool-call arguments as JSON`() {
        val connector = CountingScriptedChatConnector(
            makeInferenceResult(
                text = "",
                finishReason = FinishReason.TOOL_CALL,
                toolCalls = listOf(ToolCall("c1", "fn", mapOf("q" to "a\"b\\c\nd"))),
            ),
        )
        val listener = streamCounting(connector)
        val deltas = listener.chunks.mapNotNull { it.toolCallChunk?.argumentsDelta }
        assertEquals(listOf("{\"q\":\"a\\\"b\\\\c\\nd\"}"), deltas)
    }

    // ── 2. Finish reason and usage parity ──

    @Test
    fun `scripted streaming forwards text finish reason and usage`() {
        val connector = ScriptedChatConnector(
            makeInferenceResult(
                text = "odd",
                finishReason = FinishReason.OTHER,
                usage = TokenUsage(1, 2, 3),
            ),
        )
        val listener = stream(connector)
        assertEquals(FinishReason.OTHER, listener.chunks.last().finishReason)
        assertEquals(1, listener.completeCount)
        assertEquals(1, listener.lastUsage?.promptTokens)
        assertEquals(2, listener.lastUsage?.completionTokens)
        assertEquals(3, listener.lastUsage?.totalTokens)
    }

    @Test
    fun `counting streaming forwards text finish reason and usage`() {
        val connector = CountingScriptedChatConnector(
            makeInferenceResult(
                text = "odd",
                finishReason = FinishReason.OTHER,
                usage = TokenUsage(1, 2, 3),
            ),
        )
        val listener = streamCounting(connector)
        assertEquals(FinishReason.OTHER, listener.chunks.last().finishReason)
        assertEquals(1, listener.completeCount)
        assertEquals(1, listener.lastUsage?.promptTokens)
        assertEquals(2, listener.lastUsage?.completionTokens)
        assertEquals(3, listener.lastUsage?.totalTokens)
    }
}
