package com.cortexswarm.cortexkernel.demo.di

import com.cortexswarm.cortexkernel.demo.data.connector.StubConnector
import com.cortexswarm.cortexkernel.demo.data.connector.StubEmbeddingConnector
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepositoryImpl
import com.cortexswarm.cortexkernel.demo.domain.plugins.EchoPlugin
import com.cortexswarm.cortexkernel.demo.presentation.chat.ChatViewModel
import com.cortexswarm.cortexkernel.demo.presentation.info.InfoViewModel
import com.cortexswarm.cortexkernel.demo.presentation.settings.SettingsViewModel
import com.cortexswarm.cortexkernel.kernel.CortexKernel

class AppContainer {

    private val connector = StubConnector()
    private val kernel = CortexKernel.builder()
        .withChatCompletion(connector)
        .withEmbeddings(StubEmbeddingConnector())
        .withPlugin(EchoPlugin.plugin)
        .build()

    val chatRepository: ChatRepository = ChatRepositoryImpl(kernel)

    val chatViewModel: ChatViewModel by lazy {
        ChatViewModel(repository = chatRepository)
    }

    val settingsViewModel: SettingsViewModel by lazy {
        SettingsViewModel(repository = chatRepository)
    }

    val infoViewModel: InfoViewModel by lazy {
        InfoViewModel(repository = chatRepository)
    }
}
