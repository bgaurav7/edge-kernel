@preconcurrency import CortexKernelCore

// ModelMetadata.swift — deprecated SDK type retained for backward compatibility.
//
// New code should use `CortexKernelCore.ModelInfo` directly (re-exported as
// `ModelInfo` from ChatCompletionConnector.swift).

/// Legacy model-descriptor type.
///
/// Prefer `ModelInfo` (from `CortexKernelCore`) for all new code.
/// `ModelMetadata` is preserved so that existing call sites compile without changes.
@available(*, deprecated, renamed: "ModelInfo", message: "Use CortexKernelCore.ModelInfo instead.")
public struct ModelMetadata: Sendable {
    public let connectorId: String
    public let modelId: String
    public let modelFamily: String
    public let backend: String
    public let contextWindow: Int?
    public let modalities: [String]

    public init(
        connectorId: String = "unknown",
        modelId: String = "unknown",
        modelFamily: String = "unknown",
        backend: String = "unknown",
        contextWindow: Int? = nil,
        modalities: [String] = ["text"]
    ) {
        self.connectorId = connectorId
        self.modelId = modelId
        self.modelFamily = modelFamily
        self.backend = backend
        self.contextWindow = contextWindow
        self.modalities = modalities
    }

    /// Converts to the canonical `ModelInfo` type.
    public func toModelInfo() -> ModelInfo {
        var attrs: [String: String] = [
            "connector": connectorId,
            "family": modelFamily,
            "backend": backend,
        ]
        if let ctx = contextWindow { attrs["context_length"] = "\(ctx)" }
        return ModelInfo(modelId: modelId, attributes: attrs)
    }
}
