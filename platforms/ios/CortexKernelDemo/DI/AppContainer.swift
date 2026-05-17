import CortexKernel

@MainActor
final class AppContainer {
    private let kernel: CortexKernel
    let chatRepository: ChatRepository

    let chatViewModel: ChatViewModel
    let settingsViewModel: SettingsViewModel
    let infoViewModel: InfoViewModel

    init() {
        let chatConnector = try! LiteRtLmConnectorFactory.chatCompletion()
        let embeddingConnector = try! LiteRtLmConnectorFactory.embedding()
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
}
