import CortexKernelAiLiteRtLm
import Foundation

nonisolated enum LiteRtLmConnectorFactory {
    private nonisolated(unsafe) static var chatEngine: LiteRtLmChatCompletion?
    private nonisolated(unsafe) static var embeddingEngine: LiteRtLmEmbedding?
    private static let lock = NSLock()

    static func requireModelStaged(relativePath: String = ModelPathResolver.defaultModelRelative) throws {
        guard ModelPathResolver.exists(relativePath) else {
            throw ModelNotStagedError(relativePath: relativePath)
        }
    }

    static func chatCompletion() throws -> LiteRtLmChatCompletion {
        lock.lock()
        defer { lock.unlock() }
        if let chatEngine { return chatEngine }
        try requireModelStaged()
        let modelPath = ModelPathResolver.resolve()
        let settings = liteRtLmSettings(modelPath: modelPath)
        let engine = LiteRtLmChatCompletion(modelId: modelPath, settings: settings)
        chatEngine = engine
        return engine
    }

    static func embedding() throws -> LiteRtLmEmbedding {
        lock.lock()
        defer { lock.unlock() }
        if let embeddingEngine { return embeddingEngine }
        try requireModelStaged()
        let modelPath = ModelPathResolver.resolve()
        let settings = liteRtLmSettings(modelPath: modelPath)
        let engine = LiteRtLmEmbedding(modelId: modelPath, settings: settings)
        embeddingEngine = engine
        return engine
    }

    private static func liteRtLmSettings(modelPath: String) -> LiteRtLmSettings {
        LiteRtLmSettings(
            modelPath: modelPath,
            accelerator: .auto,
            numThreads: 4,
            enableVision: true,
            enableAudio: true,
            visionAccelerator: .gpu,
            audioAccelerator: .cpu,
            allowFallback: true,
            waitTimeoutSeconds: 120,
            maxBatchSize: 1,
            normalizeEmbeddings: true,
            historyOverflowPolicy: .rollingWindow
        )
    }
}
