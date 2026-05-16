import Foundation

/// Static connector and model descriptor surfaced through ``AgentDiagnostics``.
///
/// Connectors populate this at registration time or during the first completion call.
/// Fields are informational; the SDK does not enforce any contract on their values.
public struct ModelMetadata: Sendable {
    /// Identifier for the connector implementation (e.g. `"litert-lm"`).
    public let connectorId: String

    /// Model identifier reported by the backend (e.g. `"gemma-3-2b-it-q4"`).
    public let modelId: String

    /// High-level family label (e.g. `"gemma"`, `"llama"`).
    public let modelFamily: String

    /// Execution backend label (e.g. `"on-device"`, `"cloud"`, `"stub"`).
    public let backend: String

    /// Maximum context length in tokens; nil when unreported.
    public let contextWindow: Int?

    /// Input/output modalities supported (e.g. `["text"]`, `["text", "image"]`).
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
}
