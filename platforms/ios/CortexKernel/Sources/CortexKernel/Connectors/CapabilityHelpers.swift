import Foundation
import CortexKernelCore

/**
 * Extension properties for [ModelInfo] to check for specific model capabilities.
 */
extension ModelInfo {
    public func supportsVision() -> Bool {
        attributes["supports_vision"]?.lowercased() == "true"
    }

    public func supportsAudio() -> Bool {
        attributes["supports_audio"]?.lowercased() == "true"
    }

    public func supportsToolCalling() -> Bool {
        attributes["supports_tool_calling"]?.lowercased() == "true"
    }

    public func supportsStructuredOutput() -> Bool {
        attributes["supports_structured_output"]?.lowercased() == "true"
    }

    public func supportsEmbeddings() -> Bool {
        attributes["supports_embeddings"]?.lowercased() == "true"
    }
}
