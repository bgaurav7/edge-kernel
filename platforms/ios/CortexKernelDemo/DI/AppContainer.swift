import CortexKernel

@MainActor
final class AppContainer {
    private let connector = StubConnector()
    private let kernel: CortexKernel
    private let repository: DefaultChatRepository

    let sendMessage: SendMessageUseCase
    let clearChat: ClearChatUseCase
    let updateInstructions: UpdateInstructionsUseCase
    let fetchModelInfo: FetchModelInfoUseCase

    let chatViewModel: ChatViewModel
    let settingsViewModel: SettingsViewModel
    let infoViewModel: InfoViewModel

    init() {
        kernel = CortexKernel.builder().addConnector(connector).build()
        repository = DefaultChatRepository(kernel: kernel, connector: connector)
        sendMessage = SendMessageUseCase(repository: repository)
        clearChat = ClearChatUseCase(repository: repository)
        updateInstructions = UpdateInstructionsUseCase(repository: repository)
        fetchModelInfo = FetchModelInfoUseCase(repository: repository)
        chatViewModel = ChatViewModel(
            sendMessage: sendMessage,
            clearChat: clearChat,
            repository: repository
        )
        settingsViewModel = SettingsViewModel(
            updateInstructions: updateInstructions,
            sendMessage: sendMessage,
            repository: repository
        )
        infoViewModel = InfoViewModel(
            fetchModelInfo: fetchModelInfo,
            repository: repository
        )
    }
}
