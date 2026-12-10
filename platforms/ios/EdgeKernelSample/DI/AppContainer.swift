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
    let chatThreads: ChatThreads
    let chatViewModel: ChatViewModel
    let settingsViewModel: SettingsViewModel
    let infoViewModel: InfoViewModel
    let toolsViewModel: ToolsViewModel
    let structuredViewModel: StructuredViewModel
    let plannerViewModel: PlannerViewModel
    let groupChatViewModel: GroupChatViewModel
    let visionViewModel: MediaViewModel
    let audioViewModel: MediaViewModel
    let performanceViewModel: PerformanceViewModel
    let backendsViewModel: BackendsViewModel
    let accuracyViewModel: AccuracyViewModel
    let edgeEvalViewModel: EdgeEvalViewModel
    let history: RunHistory

    private init(
        repository: ChatRepository, threads: ChatThreads, tools: ToolsViewModel, structured: StructuredViewModel,
        planner: PlannerViewModel, groupChat: GroupChatViewModel,
        vision: MediaViewModel, audio: MediaViewModel, performance: PerformanceViewModel,
        backends: BackendsViewModel, accuracy: AccuracyViewModel, edgeEval: EdgeEvalViewModel, history: RunHistory
    ) {
        performanceViewModel = performance
        backendsViewModel = backends
        accuracyViewModel = accuracy
        edgeEvalViewModel = edgeEval
        self.history = history
        toolsViewModel = tools
        structuredViewModel = structured
        plannerViewModel = planner
        groupChatViewModel = groupChat
        visionViewModel = vision
        audioViewModel = audio
        self.chatRepository = repository
        chatThreads = threads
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
        guard let planner = try? PlannerViewModel(connector: chatConnector) else { return nil }
        let groupChat = GroupChatViewModel(connector: chatConnector)
        guard let vision = try? MediaViewModel(connector: chatConnector, question: "What is in this image?"),
              let audio = try? MediaViewModel(connector: chatConnector, question: "What is said in this clip?")
        else { return nil }
        let history = RunHistory(dir: ModelPathResolver.documentsURL.appendingPathComponent("lab-runs"))
        guard let performance = try? PerformanceViewModel(connector: chatConnector, history: history) else { return nil }
        // A fresh session on one accelerator, for the Backends screen. Building it does not fail when the accelerator
        // is missing; the first generation does, and the screen shows that as "unavailable".
        let backendThreads = BackendThreads()
        let backends = BackendsViewModel(connectorFor: { accelerator in
            let thread = AgentThread(runtime: EdgeKernelRuntime.getRuntime(), modelPath: modelPath)
            backendThreads.keep(thread) // the session ends with its thread, so the thread must outlive the connector
            var settings = AiSettings(modelPath: modelPath)
            settings.accelerator = accelerator
            settings.allowFallback = accelerator == .auto // a named backend that cannot run must fail, not quietly run on another one
            settings.waitTimeoutSeconds = 120
            settings.historyOverflowPolicy = .rollingWindow
            return LiteRtLm.makeChatCompletion(session: thread.session, settings: settings)
        }, history: history)
        guard let accuracy = try? AccuracyViewModel(connector: chatConnector, history: history),
              let edgeEval = try? EdgeEvalViewModel(
                connector: chatConnector, dir: ModelPathResolver.documentsURL.appendingPathComponent("edgemmeval"), history: history)
        else { return nil }
        return AppContainer(
            repository: DefaultChatRepository(threads: threads), threads: threads, tools: tools, structured: structured,
            planner: planner, groupChat: groupChat,
            vision: vision, audio: audio, performance: performance,
            backends: backends, accuracy: accuracy, edgeEval: edgeEval, history: history)
    }

    static func stagingErrorMessage() -> String {
        ModelNotStagedError(relativePath: ModelPathResolver.defaultModelRelative).localizedDescription
    }
}

/// Holds the Backends screen's current thread. Only one model session lives at a time: the previous thread is
/// dropped before the next backend starts, because a second live session on the model crashes the native layer.
private final class BackendThreads: @unchecked Sendable {
    private var threads: [AgentThread] = []
    private let lock = NSLock()

    func keep(_ thread: AgentThread) {
        lock.lock(); defer { lock.unlock() }
        threads = [thread]
    }
}
