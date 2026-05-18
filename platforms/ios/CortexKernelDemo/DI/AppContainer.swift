import CortexKernel
import CortexKernelAiLiteRtLmKit
import CortexKernelMemoryKit
import Foundation

@MainActor
final class AppContainer {
    let chatRepository: ChatRepository
    let chatViewModel: ChatViewModel
    let settingsViewModel: SettingsViewModel
    let infoViewModel: InfoViewModel

    private init(repository: ChatRepository) {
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
        guard let kernel = try? CortexKernel.builder()
            .withChatCompletion(chatConnector)
            .withEmbeddings(embeddingConnector)
            .withPlugin(EchoPlugin.plugin)
            .build()
        else { return nil }
        let repository = DefaultChatRepository(kernel: kernel, chatConnector: chatConnector)
        return AppContainer(repository: repository)
    }

    static func stagingErrorMessage() -> String {
        ModelNotStagedError(relativePath: ModelPathResolver.defaultModelRelative).localizedDescription
    }
}
