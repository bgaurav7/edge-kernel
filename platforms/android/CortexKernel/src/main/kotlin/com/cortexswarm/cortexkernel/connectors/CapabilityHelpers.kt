package com.cortexswarm.cortexkernel.connectors

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ModelInfo

/**
 * Convenience extensions for [ModelInfo] to check for specific capabilities.
 *
 * These helpers look for conventional keys in the [ModelInfo.attributes] map
 * populated by connectors.
 */

/** True if the model supports image content parts. */
fun ModelInfo.supportsVision(): Boolean =
    attributes["supports_vision"]?.toBoolean() ?: false

/** True if the model supports audio content parts. */
fun ModelInfo.supportsAudio(): Boolean =
    attributes["supports_audio"]?.toBoolean() ?: false

/** True if the model supports automatic tool calling. */
fun ModelInfo.supportsToolCalling(): Boolean =
    attributes["supports_tool_calling"]?.toBoolean() ?: false

/** True if the model supports structured output (constrained decoding). */
fun ModelInfo.supportsStructuredOutput(): Boolean =
    attributes["supports_structured_output"]?.toBoolean() ?: false

/** Returns the set of supported modalities reported by the model. */
fun ModelInfo.supportedModalities(): Set<String> =
    attributes["supported_modalities"]?.split(",")?.map { it.trim() }?.toSet() ?: emptySet()
