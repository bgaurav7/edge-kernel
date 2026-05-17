import Foundation
import CortexKernelCore

/**
 * Convenience extensions for `ModelInfo` to check for specific capabilities.
 *
 * These helpers look for conventional keys in the `ModelInfo.attributes` map
 * populated by connectors.
 */
public extension ModelInfo {
    /// True if the model supports image content parts.
    var supportsVision: Bool {
        attributes["supports_vision"] == "true"
    }

    /// True if the model supports audio content parts.
    var supportsAudio: Bool {
        attributes["supports_audio"] == "true"
    }

    /// True if the model supports automatic tool calling.
    var supportsToolCalling: Bool {
        attributes["supports_tool_calling"] == "true"
    }

    /// True if the model supports structured output (constrained decoding).
    var supportsStructuredOutput: Bool {
        attributes["supports_structured_output"] == "true"
    }

    /// Returns the set of supported modalities reported by the model.
    var supportedModalities: Set<String> {
        Set(attributes["supported_modalities"]?.split(separator: ",").map { String($0).trimmingCharacters(in: .whitespaces) } ?? [])
    }
}
