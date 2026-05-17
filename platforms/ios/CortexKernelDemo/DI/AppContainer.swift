import CortexKernel

@MainActor
final class AppContainer {
    private let connector = StubConnector()
    private let kernel: CortexKernel
    private let repository: DefaultChatRepository

    let sendMessage: SendMessageUseCase
    let clearChat: ClearChatUseCase
    let cancelGeneration: CancelGenerationUseCase
    let updateInstructions: UpdateInstructionsUseCase
    let fetchModelInfo: FetchModelInfoUseCase
    let getDiagnostics: GetDiagnosticsUseCase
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
            .addChatCompletionConnector(connector)
            .addPlugin(EchoPlugin.plugin)
            .build()
        repository = DefaultChatRepository(kernel: kernel, connector: connector)
        sendMessage = SendMessageUseCase(repository: repository)
        clearChat = ClearChatUseCase(repository: repository)
        cancelGeneration = CancelGenerationUseCase(repository: repository)
        updateInstructions = UpdateInstructionsUseCase(repository: repository)
        fetchModelInfo = FetchModelInfoUseCase(repository: repository)
        getDiagnostics = GetDiagnosticsUseCase(repository: repository)
        getTemplates = GetTemplatesUseCase(repository: repository)
        selectTemplate = SelectTemplateUseCase(repository: repository)
        updateTemplateVariables = UpdateTemplateVariablesUseCase(repository: repository)
        getPlugins = GetPluginsUseCase(repository: repository)
        setPluginEnabled = SetPluginEnabledUseCase(repository: repository)
        invokePluginFunction = InvokePluginFunctionUseCase(repository: repository)
        chatViewModel = ChatViewModel(
            sendMessage: sendMessage,
            clearChat: clearChat,
            cancelGeneration: cancelGeneration,
            repository: repository
        )
        settingsViewModel = SettingsViewModel(
            updateInstructions: updateInstructions,
            sendMessage: sendMessage,
            getTemplates: getTemplates,
            selectTemplate: selectTemplate,
            updateTemplateVariables: updateTemplateVariables,
            getPlugins: getPlugins,
            setPluginEnabledUseCase: setPluginEnabled,
            repository: repository
        )
        infoViewModel = InfoViewModel(
            fetchModelInfo: fetchModelInfo,
            getDiagnostics: getDiagnostics,
            getPlugins: getPlugins,
            invokePluginFunction: invokePluginFunction,
            repository: repository
        )
    }
}
