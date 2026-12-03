package io.github.bgaurav7.edgekernel

import io.github.bgaurav7.edgekernel.connectors.ChatMessage
import io.github.bgaurav7.edgekernel.connectors.ChatRole
import io.github.bgaurav7.edgekernel.connectors.ConstrainedDecoding
import io.github.bgaurav7.edgekernel.connectors.ConstraintType
import io.github.bgaurav7.edgekernel.connectors.ContentPart
import io.github.bgaurav7.edgekernel.connectors.ContentPartType
import io.github.bgaurav7.edgekernel.connectors.ExecutionSettings
import io.github.bgaurav7.edgekernel.connectors.FinishReason
import io.github.bgaurav7.edgekernel.connectors.InferenceResult
import io.github.bgaurav7.edgekernel.connectors.ModelInfo
import io.github.bgaurav7.edgekernel.connectors.StreamChunk
import io.github.bgaurav7.edgekernel.connectors.StreamingCapability
import io.github.bgaurav7.edgekernel.connectors.ToolCall
import io.github.bgaurav7.edgekernel.connectors.ToolCallChunk
import io.github.bgaurav7.edgekernel.connectors.ToolChoice
import io.github.bgaurav7.edgekernel.connectors.ToolChoiceMode
import io.github.bgaurav7.edgekernel.connectors.ToolDefinition
import io.github.bgaurav7.edgekernel.connectors.ToolParameter
import io.github.bgaurav7.edgekernel.connectors.ToolParameterType
import io.github.bgaurav7.edgekernel.connectors.ToolResult
import io.github.bgaurav7.edgekernel.connectors.TokenUsage
import io.github.bgaurav7.edgekernel.connectors.ChatCompletionConnector
import io.github.bgaurav7.edgekernel.connectors.EmbeddingConnector
import io.github.bgaurav7.edgekernel.connectors.StreamingListener
import io.github.bgaurav7.edgekernel.connectors.defaultExecutionSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * Compile-time and API parity verification for [CoreTypeAliases].
 *
 * These tests verify that each alias resolves to the expected Core type and that
 * basic construction works. Failures here indicate an alias points to a non-existent
 * or renamed Core class.
 */
class CoreTypeAliasParityTest {

    // ── Foundational types ────────────────────────────────────────────────

    @Test
    fun `ChatRole alias resolves and values are accessible`() {
        val role: ChatRole = ChatRole.USER
        assertNotNull(role)
    }

    @Test
    fun `ContentPartType alias resolves`() {
        val t: ContentPartType = ContentPartType.TEXT
        assertNotNull(t)
    }

    @Test
    fun `FinishReason alias resolves`() {
        val r: FinishReason = FinishReason.STOP
        assertNotNull(r)
    }

    @Test
    fun `TokenUsage alias constructs and fields are readable`() {
        val usage = TokenUsage(promptTokens = 10, completionTokens = 5, totalTokens = 15)
        assertEquals(10, usage.promptTokens)
        assertEquals(5, usage.completionTokens)
        assertEquals(15, usage.totalTokens)
    }

    @Test
    fun `ModelInfo alias constructs`() {
        val info = ModelInfo("test-model-v1", attributes = emptyMap())
        assertNotNull(info)
        assertEquals("test-model-v1", info.modelId)
    }

    @Test
    fun `StreamChunk alias constructs`() {
        val chunk = StreamChunk("hello", 0, emptyMap())
        assertEquals("hello", chunk.text)
        assertEquals(0, chunk.index)
    }

    @Test
    fun `InferenceResult alias constructs`() {
        val result = InferenceResult(text = "ok", finishReason = FinishReason.STOP, toolCalls = emptyList(), metadata = emptyMap())
        assertEquals("ok", result.text)
    }

    @Test
    fun `ExecutionSettings alias constructs`() {
        val settings = defaultExecutionSettings()
        assertNotNull(settings)
    }

    @Test
    fun `ToolCall alias constructs`() {
        val call = ToolCall("tc-1", "myFn", mapOf("x" to "1"))
        assertEquals("tc-1", call.id)
        assertEquals("myFn", call.name)
    }

    @Test
    fun `ToolResult alias constructs`() {
        val result = ToolResult("tc-1", "myFn", "done", false)
        assertEquals("tc-1", result.callId)
    }

    @Test
    fun `ToolParameterType alias resolves`() {
        val t: ToolParameterType = ToolParameterType.STRING
        assertNotNull(t)
    }

    // ── Advanced Core type aliases (Phase 1 expansion) ────────────────────

    @Test
    fun `ToolCallChunk alias class reference resolves`() {
        val cls: Class<ToolCallChunk> = ToolCallChunk::class.java
        assertNotNull(cls)
    }

    @Test
    fun `ToolChoice alias class reference resolves`() {
        val cls: Class<ToolChoice> = ToolChoice::class.java
        assertNotNull(cls)
    }

    @Test
    fun `ToolChoiceMode alias class reference resolves`() {
        val cls: Class<ToolChoiceMode> = ToolChoiceMode::class.java
        assertNotNull(cls)
    }

    @Test
    fun `ConstrainedDecoding alias class reference resolves`() {
        val cls: Class<ConstrainedDecoding> = ConstrainedDecoding::class.java
        assertNotNull(cls)
    }

    @Test
    fun `ConstraintType alias class reference resolves`() {
        val cls: Class<ConstraintType> = ConstraintType::class.java
        assertNotNull(cls)
    }

    @Test
    fun `StreamingCapability alias class reference resolves`() {
        val cls: Class<StreamingCapability> = StreamingCapability::class.java
        assertNotNull(cls)
    }

    @Test
    fun `ChatCompletionConnector alias class reference resolves`() {
        val cls: Class<ChatCompletionConnector> = ChatCompletionConnector::class.java
        assertNotNull(cls)
    }

    @Test
    fun `EmbeddingConnector alias class reference resolves`() {
        val cls: Class<EmbeddingConnector> = EmbeddingConnector::class.java
        assertNotNull(cls)
    }

    @Test
    fun `StreamingListener alias class reference resolves`() {
        val cls: Class<StreamingListener> = StreamingListener::class.java
        assertNotNull(cls)
    }
}
