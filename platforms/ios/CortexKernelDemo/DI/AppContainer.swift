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
    let getTemplates: GetTemplatesUseCase
    let selectTemplate: SelectTemplateUseCase
    let updateTemplateVariables: UpdateTemplateVariablesUseCase
    let getPlugins: GetPluginsUseCase
    let setPluginEnabled: SetPluginEnabledUseCase
    let invokePluginFunction: InvokePluginFunctionUseCase

    let chatViewModel: ChatViewModel
    let settingsViewModel: SettingsViewModel
    let infoViewModel: InfoViewModel

    init() {
        kernel = CortexKernel.builder()
            .addConnector(connector)
            .addPlugin(EchoPlugin.plugin)
            .build()
        repository = DefaultChatRepository(kernel: kernel, connector: connector)
        sendMessage = SendMessageUseCase(repository: repository)
        clearChat = ClearChatUseCase(repository: repository)
        updateInstructions = UpdateInstructionsUseCase(repository: repository)
        fetchModelInfo = FetchModelInfoUseCase(repository: repository)
        getTemplates = GetTemplatesUseCase(repository: repository)
        selectTemplate = SelectTemplateUseCase(repository: repository)
        updateTemplateVariables = UpdateTemplateVariablesUseCase(repository: repository)
        getPlugins = GetPluginsUseCase(repository: repository)
        setPluginEnabled = SetPluginEnabledUseCase(repository: repository)
        invokePluginFunction = InvokePluginFunctionUseCase(repository: repository)
        chatViewModel = ChatViewModel(
            sendMessage: sendMessage,
            clearChat: clearChat,
            repository: repository
        )
        settingsViewModel = SettingsViewModel(
            updateInstructions: updateInstructions,
            sendMessage: sendMessage,
            getTemplates: getTemplates,
            selectTemplate: selectTemplate,
            updateTemplateVariables: updateTemplateVariables,
            repository: repository
        )
        infoViewModel = InfoViewModel(
            fetchModelInfo: fetchModelInfo,
            getPlugins: getPlugins,
            setPluginEnabledUseCase: setPluginEnabled,
            invokePluginFunction: invokePluginFunction
        )
    }
}
