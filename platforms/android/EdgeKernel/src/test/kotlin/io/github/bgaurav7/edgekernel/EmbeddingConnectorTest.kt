package io.github.bgaurav7.edgekernel

import io.github.bgaurav7.edgekernel.connectors.ModelInfo
import io.github.bgaurav7.edgekernel.connectors.EmbeddingConnector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Smoke tests for [EmbeddingConnector].
 *
 * Uses a minimal stub implementation — no native model required.
 */
class EmbeddingConnectorTest {

    // ── Stub connector ────────────────────────────────────────────────────

    private class StubEmbeddingConnector(
        private val dim: Int = 4,
        private val modelId: String = "embed-stub-v1",
    ) : EmbeddingConnector {

        override fun generateEmbedding(text: String): List<Float> =
            List(dim) { i -> (i + text.length).toFloat() / 100f }

        override fun generateEmbeddings(texts: List<String>): List<List<Float>> =
            texts.map { generateEmbedding(it) }

        override fun fetchModelInfo(): ModelInfo =
            ModelInfo(modelId, attributes = emptyMap())

        override fun fetchModelId(): String = modelId

        override fun fetchAttributes(): Map<String, String> = emptyMap()
        override fun cancel() {}
    }

    private val connector = StubEmbeddingConnector()

    // ── generateEmbedding ─────────────────────────────────────────────────

    @Test
    fun `generateEmbedding returns non-empty vector`() {
        val result = connector.generateEmbedding("hello")
        assertTrue("embedding must be non-empty", result.isNotEmpty())
    }

    @Test
    fun `generateEmbedding returns correct dimension`() {
        val result = connector.generateEmbedding("test")
        assertEquals(4, result.size)
    }

    @Test
    fun `generateEmbedding returns Float values`() {
        val result = connector.generateEmbedding("kotlin")
        result.forEach { v -> assertTrue(v.isFinite()) }
    }

    @Test
    fun `generateEmbedding on empty string does not throw`() {
        val result = connector.generateEmbedding("")
        assertNotNull(result)
        assertEquals(4, result.size)
    }

    // ── generateEmbeddings ────────────────────────────────────────────────

    @Test
    fun `generateEmbeddings returns one vector per input`() {
        val texts = listOf("alpha", "beta", "gamma")
        val result = connector.generateEmbeddings(texts)
        assertEquals(3, result.size)
    }

    @Test
    fun `generateEmbeddings on empty list returns empty list`() {
        val result = connector.generateEmbeddings(emptyList())
        assertTrue(result.isEmpty())
    }

    @Test
    fun `generateEmbeddings preserves order`() {
        val texts = listOf("first", "second")
        val batch = connector.generateEmbeddings(texts)
        val single0 = connector.generateEmbedding("first")
        val single1 = connector.generateEmbedding("second")
        assertEquals(single0, batch[0])
        assertEquals(single1, batch[1])
    }

    @Test
    fun `generateEmbeddings single element equals generateEmbedding`() {
        val text = "singleton"
        val batch = connector.generateEmbeddings(listOf(text))
        val single = connector.generateEmbedding(text)
        assertEquals(single, batch[0])
    }

    // ── fetchModelInfo ────────────────────────────────────────────────────

    @Test
    fun `fetchModelInfo returns non-null ModelInfo`() {
        val info = connector.fetchModelInfo()
        assertNotNull(info)
    }

    @Test
    fun `fetchModelInfo modelId is correct`() {
        val info = connector.fetchModelInfo()
        assertEquals("embed-stub-v1", info.modelId)
    }

    @Test
    fun `fetchModelInfo is callable multiple times`() {
        val a = connector.fetchModelInfo()
        val b = connector.fetchModelInfo()
        assertEquals(a.modelId, b.modelId)
    }
}
