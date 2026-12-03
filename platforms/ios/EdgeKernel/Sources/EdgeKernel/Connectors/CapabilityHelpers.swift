import Foundation
import EdgeKernelCoreKit

/**
 * Extension properties for [ModelInfo] to check for specific model capabilities.
 */
extension ModelInfo {
    public func supportsVision() -> Bool {
        attributes[MetadataKeys.supportsVision]?.lowercased() == MetadataValues.valueTrue
    }

    public func supportsAudio() -> Bool {
        attributes[MetadataKeys.supportsAudio]?.lowercased() == MetadataValues.valueTrue
    }

    public func supportsToolCalling() -> Bool {
        attributes[MetadataKeys.supportsToolCalling]?.lowercased() == MetadataValues.valueTrue
    }

    public func supportsStructuredOutput() -> Bool {
        attributes[MetadataKeys.supportsStructuredOutput]?.lowercased() == MetadataValues.valueTrue
    }

    public func supportsEmbeddings() -> Bool {
        attributes[MetadataKeys.supportsEmbeddings]?.lowercased() == MetadataValues.valueTrue
    }
}
