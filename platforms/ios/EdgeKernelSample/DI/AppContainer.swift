import EdgeKernel
import EdgeKernelAIKit
import EdgeKernelMemoryKit
import EdgeKernelCoreKit
import EdgeKernelLab
import Foundation
import SampleKit

@MainActor
final class AppContainer {
    let chatRepository: ChatRepository
    let chatViewModel: ChatViewModel
    let settingsViewModel: SettingsViewModel
    let infoViewModel: InfoViewModel
    let toolsViewModel: ToolsViewModel
    let structuredViewModel: StructuredViewModel
    let visionViewModel: MediaViewModel
    let audioViewModel: MediaViewModel
    let performanceViewModel: PerformanceViewModel

    private init(
        repository: ChatRepository, tools: ToolsViewModel, structured: StructuredViewModel,
        vision: MediaViewModel, audio: MediaViewModel, performance: PerformanceViewModel
    ) {
        performanceViewModel = performance
        toolsViewModel = tools
        structuredViewModel = structured
        visionViewModel = vision
        audioViewModel = audio
        self.chatRepository = repository
        chatViewModel = ChatViewModel(repository: repository)
        settingsViewModel = SettingsViewModel(repository: repository)
        infoViewModel = InfoViewModel(repository: repository)
    }

    /// Returns `nil` when the LiteRT-LM model is not staged (see `ModelNotStagedError`).
    static func make() -> AppContainer? {
        let relative = ModelPathResolver.defaultModelRelative
        guard ModelPathResolver.exists(relative) else { return nil }
        let modelPath = ModelPathResolver.resolve(relative)
        let chatConnector = LiteRtLmConnectorFactory.chatCompletion(modelPath: modelPath)
        let embeddingConnector = LiteRtLmConnectorFactory.embedding(modelPath: modelPath)
        // Each chat conversation is an AgentThread; its kernel talks through that thread's session.
        guard let threads = try? ChatThreads(make: {
            let thread = AgentThread(runtime: EdgeKernelRuntime.getRuntime(), modelPath: modelPath)
            // shortcut: these repeat the factory's private defaults, until core offers a session overload.
            var settings = AiSettings(modelPath: modelPath)
            settings.accelerator = .auto
            settings.numThreads = 4
            settings.enableVision = true
            settings.enableAudio = true
            settings.visionAccelerator = .gpu
            settings.audioAccelerator = .cpu
            settings.allowFallback = true
            settings.waitTimeoutSeconds = 120
            settings.maxBatchSize = 1
            settings.historyOverflowPolicy = .rollingWindow
            let connector = LiteRtLm.makeChatCompletion(session: thread.session, settings: settings)
            let kernel = try Kernel.builder()
                .withChatCompletion(connector as! LiteRtLmChatCompletion)
                .withEmbeddings(embeddingConnector)
                .withPlugin(EchoPlugin.plugin)
                .build()
            return ChatThread(thread: thread, kernel: kernel)
        }) else { return nil }
        guard let tools = try? ToolsViewModel(connector: chatConnector) else { return nil }
        guard let structured = try? StructuredViewModel(connector: chatConnector) else { return nil }
        guard let vision = try? MediaViewModel(connector: chatConnector, question: "What is in this image?"),
              let audio = try? MediaViewModel(connector: chatConnector, question: "What is said in this clip?")
        else { return nil }
        guard let performance = try? PerformanceViewModel(connector: chatConnector) else { return nil }
        return AppContainer(
            repository: DefaultChatRepository(threads: threads), tools: tools, structured: structured,
            vision: vision, audio: audio, performance: performance)
    }

    static func stagingErrorMessage() -> String {
        ModelNotStagedError(relativePath: ModelPathResolver.defaultModelRelative).localizedDescription
    }
}
