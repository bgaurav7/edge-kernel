package io.github.bgaurav7.litekernel.connectors

/**
 * Extension properties for [ModelInfo] to check for specific model capabilities.
 */
fun ModelInfo.supportsVision(): Boolean =
    attributes[MetadataKeys.SUPPORTS_VISION]?.lowercase() == MetadataValues.VALUE_TRUE

fun ModelInfo.supportsAudio(): Boolean =
    attributes[MetadataKeys.SUPPORTS_AUDIO]?.lowercase() == MetadataValues.VALUE_TRUE

fun ModelInfo.supportsToolCalling(): Boolean =
    attributes[MetadataKeys.SUPPORTS_TOOL_CALLING]?.lowercase() == MetadataValues.VALUE_TRUE

fun ModelInfo.supportsStructuredOutput(): Boolean =
    attributes[MetadataKeys.SUPPORTS_STRUCTURED_OUTPUT]?.lowercase() == MetadataValues.VALUE_TRUE

fun ModelInfo.supportsEmbeddings(): Boolean =
    attributes[MetadataKeys.SUPPORTS_EMBEDDINGS]?.lowercase() == MetadataValues.VALUE_TRUE
