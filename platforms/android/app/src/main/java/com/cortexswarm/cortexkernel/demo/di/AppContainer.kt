package com.cortexswarm.cortexkernel.demo.di

import com.cortexswarm.cortexkernel.demo.data.connector.StubConnector
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepositoryImpl
import com.cortexswarm.cortexkernel.demo.domain.plugins.EchoPlugin
import com.cortexswarm.cortexkernel.demo.domain.usecases.ClearChatUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.FetchModelInfoUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.SendMessageUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.UpdateInstructionsUseCase
import com.cortexswarm.cortexkernel.demo.presentation.chat.ChatViewModel
import com.cortexswarm.cortexkernel.demo.presentation.info.InfoViewModel
import com.cortexswarm.cortexkernel.demo.presentation.plugins.PluginsViewModel
import com.cortexswarm.cortexkernel.demo.presentation.settings.SettingsViewModel
import com.cortexswarm.cortexkernel.kernel.CortexKernel

class AppContainer {

    private val connector = StubConnector()
    private val kernel = CortexKernel.builder()
        .addConnector(connector)
        .addPlugin(EchoPlugin.plugin)
        .build()

    val chatRepository: ChatRepository = ChatRepositoryImpl(kernel, connector)

    val sendMessage = SendMessageUseCase(chatRepository)
    val clearChat = ClearChatUseCase(chatRepository)
    val updateInstructions = UpdateInstructionsUseCase(chatRepository)
    val fetchModelInfo = FetchModelInfoUseCase(chatRepository)

    val chatViewModel: ChatViewModel by lazy {
        ChatViewModel(
            sendMessage = sendMessage,
            clearChat = clearChat,
            repository = chatRepository,
        )
    }

    val settingsViewModel: SettingsViewModel by lazy {
        SettingsViewModel(
            updateInstructions = updateInstructions,
            sendMessage = sendMessage,
            repository = chatRepository,
        )
    }

    val infoViewModel: InfoViewModel by lazy {
        InfoViewModel(
            fetchModelInfo = fetchModelInfo,
            repository = chatRepository,
        )
    }

    val pluginsViewModel: PluginsViewModel by lazy {
        PluginsViewModel(kernel = kernel)
    }
}
