package com.cortexswarm.cortexkernel.demo.data.connector

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ModelInfo
import com.cortexswarm.cortexkernel.connectors.EmbeddingConnector
import kotlin.math.abs

/** Deterministic stub embeddings for the demo app. */
class StubEmbeddingConnector : EmbeddingConnector {

    override fun generateEmbedding(text: String): List<Float> {
        val seed = abs(text.hashCode())
        return List(EMBEDDING_DIM) { i ->
            ((seed + i * 31) % 1000) / 1000f
        }
    }

    override fun generateEmbeddings(texts: List<String>): List<List<Float>> =
        texts.map { generateEmbedding(it) }

    override fun fetchModelInfo(): ModelInfo = ModelInfo(
        modelId = MODEL_ID,
        attributes = mapOf(
            "connector_name" to CONNECTOR_NAME,
            "embedding_dim" to EMBEDDING_DIM.toString(),
        ),
    )

    companion object {
        const val MODEL_ID = "stub-embedding-v1"
        const val CONNECTOR_NAME = "StubEmbedding"
        const val EMBEDDING_DIM = 4
    }
}
