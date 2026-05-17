package com.cortexswarm.cortexkernel.connectors

/**
 * Extension properties for [ModelInfo] to check for specific model capabilities.
 */
fun ModelInfo.supportsVision(): Boolean =
    attributes["supports_vision"]?.lowercase() == "true"

fun ModelInfo.supportsAudio(): Boolean =
    attributes["supports_audio"]?.lowercase() == "true"

fun ModelInfo.supportsToolCalling(): Boolean =
    attributes["supports_tool_calling"]?.lowercase() == "true"

fun ModelInfo.supportsStructuredOutput(): Boolean =
    attributes["supports_structured_output"]?.lowercase() == "true"

fun ModelInfo.supportsEmbeddings(): Boolean =
    attributes["supports_embeddings"]?.lowercase() == "true"
