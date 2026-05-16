package com.cortexswarm.cortexkernel.connectors

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ModelInfo

/**
 * Contract for on-device (or remote) text-embedding backends.
 *
 * Uses [CortexKernelCore][com.cortexswarm.com.cortexswarm.cortexkernel.core] types as
 * the canonical model layer. Mirrors the Core IDL `EmbeddingConnector` interface with
 * a coroutine-friendly Kotlin surface.
 */
interface EmbeddingConnector {

    /**
     * Generate a single embedding vector for [text].
     *
     * Implementations are expected to be blocking; callers should dispatch to
     * [kotlinx.coroutines.Dispatchers.IO].
     *
     * @param text Input text to embed.
     * @return Dense float vector whose dimensionality is determined by the loaded model.
     */
    fun generateEmbedding(text: String): List<Float>

    /**
     * Batch-generate embedding vectors for multiple texts.
     *
     * Prefer this over repeated [generateEmbedding] calls when embedding multiple
     * texts — backends can optimise batch inference to reduce overhead.
     *
     * @param texts Ordered list of input texts.
     * @return Ordered list of embedding vectors, one per input text.
     */
    fun generateEmbeddings(texts: List<String>): List<List<Float>>

    /**
     * Returns identity and capability metadata for the loaded embedding model.
     */
    fun fetchModelInfo(): ModelInfo
}
