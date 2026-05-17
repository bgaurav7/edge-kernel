package com.cortexswarm.cortexkernel.demo.di

import com.cortexswarm.cortexkernel.demo.data.connector.StubConnector
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepositoryImpl
import com.cortexswarm.cortexkernel.demo.domain.plugins.EchoPlugin
import com.cortexswarm.cortexkernel.demo.domain.usecases.CancelGenerationUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.ClearChatUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.FetchModelInfoUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.GetDiagnosticsUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.GetPluginsUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.GetTemplatesUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.InvokePluginFunctionUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.SelectTemplateUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.SendMessageUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.SetPluginEnabledUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.UpdateInstructionsUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.UpdateTemplateVariablesUseCase
import com.cortexswarm.cortexkernel.demo.presentation.chat.ChatViewModel
import com.cortexswarm.cortexkernel.demo.presentation.info.InfoViewModel
import com.cortexswarm.cortexkernel.demo.presentation.settings.SettingsViewModel
import com.cortexswarm.cortexkernel.kernel.CortexKernel

class AppContainer {

    private val connector = StubConnector()
    private val kernel = CortexKernel.builder()
        .addChatCompletionConnector(connector)
        .addPlugin(EchoPlugin.plugin)
        .build()

    val chatRepository: ChatRepository = ChatRepositoryImpl(kernel, connector)

    val sendMessage = SendMessageUseCase(chatRepository)
    val clearChat = ClearChatUseCase(chatRepository)
    val cancelGeneration = CancelGenerationUseCase(chatRepository)
    val updateInstructions = UpdateInstructionsUseCase(chatRepository)
    val fetchModelInfo = FetchModelInfoUseCase(chatRepository)
    val getDiagnostics = GetDiagnosticsUseCase(chatRepository)
    val getTemplates = GetTemplatesUseCase(chatRepository)
    val selectTemplate = SelectTemplateUseCase(chatRepository)
    val updateTemplateVariables = UpdateTemplateVariablesUseCase(chatRepository)
    val getPlugins = GetPluginsUseCase(chatRepository)
    val setPluginEnabled = SetPluginEnabledUseCase(chatRepository)
    val invokePluginFunction = InvokePluginFunctionUseCase(chatRepository)

    val chatViewModel: ChatViewModel by lazy {
        ChatViewModel(
            sendMessage = sendMessage,
            clearChat = clearChat,
            cancelGeneration = cancelGeneration,
            repository = chatRepository,
        )
    }

    val settingsViewModel: SettingsViewModel by lazy {
        SettingsViewModel(
            updateInstructions = updateInstructions,
            sendMessage = sendMessage,
            getTemplates = getTemplates,
            selectTemplate = selectTemplate,
            updateTemplateVariables = updateTemplateVariables,
            getPlugins = getPlugins,
            setPluginEnabledUseCase = setPluginEnabled,
            repository = chatRepository,
        )
    }

    val infoViewModel: InfoViewModel by lazy {
        InfoViewModel(
            fetchModelInfo = fetchModelInfo,
            getDiagnostics = getDiagnostics,
            getPlugins = getPlugins,
            setPluginEnabledUseCase = setPluginEnabled,
            invokePluginFunction = invokePluginFunction,
            repository = chatRepository,
        )
    }
}
