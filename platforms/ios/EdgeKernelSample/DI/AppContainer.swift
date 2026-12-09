import EdgeKernel
import EdgeKernelAIKit
import EdgeKernelMemoryKit
import Foundation

@MainActor
final class AppContainer {
    let chatRepository: ChatRepository
    let chatViewModel: ChatViewModel
    let settingsViewModel: SettingsViewModel
    let infoViewModel: InfoViewModel
    let toolsViewModel: ToolsViewModel

    private init(repository: ChatRepository, tools: ToolsViewModel) {
        toolsViewModel = tools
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
        guard let kernel = try? Kernel.builder()
            .withChatCompletion(chatConnector)
            .withEmbeddings(embeddingConnector)
            .withPlugin(EchoPlugin.plugin)
            .build()
        else { return nil }
        let repository = DefaultChatRepository(kernel: kernel, chatConnector: chatConnector)
        guard let tools = try? ToolsViewModel(connector: chatConnector) else { return nil }
        return AppContainer(repository: repository, tools: tools)
    }

    static func stagingErrorMessage() -> String {
        ModelNotStagedError(relativePath: ModelPathResolver.defaultModelRelative).localizedDescription
    }
}
