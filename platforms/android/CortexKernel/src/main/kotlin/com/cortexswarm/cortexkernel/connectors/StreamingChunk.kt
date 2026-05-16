package com.cortexswarm.cortexkernel.connectors

/**
 * A single incremental token chunk emitted during a streaming completion.
 *
 * @param textDelta Partial text for this chunk. Empty on the final sentinel.
 * @param isFinal   `true` on the last chunk; signals end of stream.
 * @param modelId   Connector-reported model identifier (present on the final chunk).
 */
data class StreamingChunk(
    val textDelta: String,
    val isFinal: Boolean = false,
    val modelId: String? = null,
)
