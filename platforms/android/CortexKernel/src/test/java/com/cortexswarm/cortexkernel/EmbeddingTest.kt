package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.connectors.EmbeddingConnector
import com.cortexswarm.cortexkernel.connectors.ModelInfo
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.kernel.Kernel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class EmbeddingTest {

    private class FakeEmbeddingConnector : EmbeddingConnector {
        override fun generateEmbedding(text: String): List<Float> = listOf(0.1f, 0.2f)
        override fun generateEmbeddings(texts: List<String>): List<List<Float>> = texts.map { listOf(0.1f) }
        override fun fetchModelInfo(): ModelInfo = ModelInfo("embed-v1", emptyMap())
    }

    @Test
    fun `embedding connector can be registered and retrieved`() {
        val connector = FakeEmbeddingConnector()
        val kernel = CortexKernel.builder()
            .addEmbeddingConnector(connector)
            .build()

        val retrieved = kernel.getEmbeddingConnector()
        assertNotNull(retrieved)
        assertEquals(connector, retrieved)
        
        assertEquals(listOf(0.1f, 0.2f), kernel.getRequiredEmbeddingConnector().generateEmbedding("test"))
    }

    @Test
    fun `embedding connector registration via DSL`() {
        val connector = FakeEmbeddingConnector()
        val kernel = Kernel {
            addEmbeddingConnector(connector)
        }

        assertNotNull(kernel.getEmbeddingConnector())
    }
}
