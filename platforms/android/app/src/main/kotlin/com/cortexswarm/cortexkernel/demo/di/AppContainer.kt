package com.cortexswarm.cortexkernel.demo.di

import android.content.Context
import com.cortexswarm.cortexkernel.ai.litertlm.LiteRtLmConnectorFactory
import com.cortexswarm.cortexkernel.demo.data.connector.ModelNotStagedException
import com.cortexswarm.cortexkernel.demo.data.connector.ModelPathResolver
import com.cortexswarm.cortexkernel.demo.data.DemoUserContextStore
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepositoryImpl
import com.cortexswarm.cortexkernel.demo.domain.plugins.EchoPlugin
import com.cortexswarm.cortexkernel.demo.presentation.chat.ChatViewModel
import com.cortexswarm.cortexkernel.demo.presentation.info.InfoViewModel
import com.cortexswarm.cortexkernel.demo.presentation.settings.SettingsViewModel
import com.cortexswarm.cortexkernel.kernel.CortexKernel

class AppContainer(context: Context) {

    private val appContext = context.applicationContext
    private val modelPath = stagedModelPath(appContext)
    private val chatConnector = LiteRtLmConnectorFactory.chatCompletion(modelPath)

    private val kernel = CortexKernel.builder()
        .withChatCompletion(chatConnector)
        .withEmbeddings(LiteRtLmConnectorFactory.embedding(modelPath))
        .withPlugin(EchoPlugin.plugin)
        .build()

    val chatRepository: ChatRepository = ChatRepositoryImpl(
        kernel = kernel,
        userContextStore = DemoUserContextStore(appContext),
    )

    val chatViewModel: ChatViewModel by lazy {
        ChatViewModel(repository = chatRepository)
    }

    val settingsViewModel: SettingsViewModel by lazy {
        SettingsViewModel(repository = chatRepository)
    }

    val infoViewModel: InfoViewModel by lazy {
        InfoViewModel(repository = chatRepository)
    }

    private companion object {
        fun stagedModelPath(context: Context): String {
            val relative = ModelPathResolver.DEFAULT_MODEL_RELATIVE
            if (!ModelPathResolver.exists(context, relative)) {
                throw ModelNotStagedException(relative)
            }
            return ModelPathResolver.resolve(context, relative)
        }
    }
}
