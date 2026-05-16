import Foundation

struct ModelInfo: Sendable {
    let connectorName: String
    let modelId: String
    let turnCount: Int
    let modelName: String
    let modelFamily: String
    let backend: String
    let contextWindow: Int
    let supportedModalities: [String]

    init(
        connectorName: String,
        modelId: String,
        turnCount: Int,
        modelName: String? = nil,
        modelFamily: String = "stub",
        backend: String = "on-device-simulated",
        contextWindow: Int = 8192,
        supportedModalities: [String] = ["text"]
    ) {
        self.connectorName = connectorName
        self.modelId = modelId
        self.turnCount = turnCount
        self.modelName = modelName ?? modelId
        self.modelFamily = modelFamily
        self.backend = backend
        self.contextWindow = contextWindow
        self.supportedModalities = supportedModalities
    }
}
