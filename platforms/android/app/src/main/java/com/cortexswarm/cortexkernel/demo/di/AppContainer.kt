package com.cortexswarm.cortexkernel.demo.di

import android.content.Context
import com.cortexswarm.cortexkernel.demo.data.connector.LiteRtLmConnectorFactory
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepositoryImpl
import com.cortexswarm.cortexkernel.demo.domain.plugins.EchoPlugin
import com.cortexswarm.cortexkernel.demo.presentation.chat.ChatViewModel
import com.cortexswarm.cortexkernel.demo.presentation.info.InfoViewModel
import com.cortexswarm.cortexkernel.demo.presentation.settings.SettingsViewModel
import com.cortexswarm.cortexkernel.kernel.CortexKernel

class AppContainer(context: Context) {

    private val appContext = context.applicationContext
    private val chatConnector = LiteRtLmConnectorFactory.chatCompletion(appContext)

    private val kernel = CortexKernel.builder()
        .withChatCompletion(chatConnector)
        .withEmbeddings(LiteRtLmConnectorFactory.embedding(appContext))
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
