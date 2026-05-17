package com.cortexswarm.cortexkernel.demo.data.connector

import android.content.Context
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ModelInfo
import com.cortexswarm.cortexkernel.connectors.EmbeddingConnector

/**
 * Adapts Core [LiteRtLmEmbedding] to the SDK [EmbeddingConnector] contract.
 */
class LiteRtLmEmbeddingConnector(
    private val context: Context,
) : EmbeddingConnector {

    override fun generateEmbedding(text: String): List<Float> =
        LiteRtLmConnectorFactory.embedding(context).generateEmbedding(text)

    override fun generateEmbeddings(texts: List<String>): List<List<Float>> =
        LiteRtLmConnectorFactory.embedding(context).generateEmbeddings(texts)

    override fun fetchModelInfo(): ModelInfo =
        LiteRtLmConnectorFactory.embedding(context).fetchModelInfo()
}
