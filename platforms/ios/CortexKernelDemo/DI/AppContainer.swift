import CortexKernel

@MainActor
final class AppContainer {
    private let connector = StubConnector()
    private let kernel: CortexKernel
    let chatRepository: ChatRepository

    let chatViewModel: ChatViewModel
    let settingsViewModel: SettingsViewModel
    let infoViewModel: InfoViewModel

    init() {
        kernel = CortexKernel.builder()
            .withChatCompletion(connector)
            .withEmbeddings(StubEmbeddingConnector())
            .withPlugin(EchoPlugin.plugin)
            .build()
        let repository = DefaultChatRepository(kernel: kernel, connector: connector)
        chatRepository = repository
        chatViewModel = ChatViewModel(repository: repository)
        settingsViewModel = SettingsViewModel(repository: repository)
        infoViewModel = InfoViewModel(repository: repository)
    }
}
