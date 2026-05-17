package com.cortexswarm.cortexkernel

import com.cortexswarm.com.cortexswarm.cortexkernel.core.EmbeddingConnector
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ModelInfo
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class EmbeddingTest {

    private class FakeEmbeddingConnector : EmbeddingConnector {
        override fun generateEmbedding(text: String): List<Float> = listOf(0.1f, 0.2f)
        override fun generateEmbeddings(texts: List<String>): List<List<Float>> = texts.map { listOf(0.1f) }
        override fun fetchModelInfo(): ModelInfo = ModelInfo("embed-v1", emptyMap())
        override fun fetchModelId(): String = "embed-v1"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
    }

    @Test
    fun `embedding connector can be registered and retrieved`() {
        val connector = FakeEmbeddingConnector()
        val kernel = CortexKernel.builder()
            .withEmbeddings(connector)
            .build()

        val retrieved = kernel.getService<EmbeddingConnector>()
        assertNotNull(retrieved)
        assertEquals(connector, retrieved)

        assertEquals(
            listOf(0.1f, 0.2f),
            kernel.getRequiredService<EmbeddingConnector>().generateEmbedding("test"),
        )
    }

    @Test
    fun `embedding connector registration via builder`() {
        val connector = FakeEmbeddingConnector()
        val kernel = CortexKernel.builder()
            .withEmbeddings(connector)
            .build()

        assertNotNull(kernel.getService<EmbeddingConnector>())
    }
}
