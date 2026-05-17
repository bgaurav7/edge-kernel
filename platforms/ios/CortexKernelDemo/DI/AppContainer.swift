import CortexKernel
import CortexKernelAiLiteRtLmKit
import Foundation

@MainActor
final class AppContainer {
    private let kernel: CortexKernel
    let chatRepository: ChatRepository

    let chatViewModel: ChatViewModel
    let settingsViewModel: SettingsViewModel
    let infoViewModel: InfoViewModel

    init() {
        let modelPath = Self.stagedModelPath()
        let chatConnector = LiteRtLmConnectorFactory.chatCompletion(modelPath: modelPath)
        let embeddingConnector = LiteRtLmConnectorFactory.embedding(modelPath: modelPath)
        kernel = CortexKernel.builder()
            .withChatCompletion(chatConnector)
            .withEmbeddings(embeddingConnector)
            .withPlugin(EchoPlugin.plugin)
            .build()
        let repository = DefaultChatRepository(kernel: kernel, chatConnector: chatConnector)
        chatRepository = repository
        chatViewModel = ChatViewModel(repository: repository)
        settingsViewModel = SettingsViewModel(repository: repository)
        infoViewModel = InfoViewModel(repository: repository)
    }

    private static func stagedModelPath() -> String {
        let relative = ModelPathResolver.defaultModelRelative
        guard ModelPathResolver.exists(relative) else {
            fatalError(ModelNotStagedError(relativePath: relative).localizedDescription)
        }
        return ModelPathResolver.resolve(relative)
    }
}
