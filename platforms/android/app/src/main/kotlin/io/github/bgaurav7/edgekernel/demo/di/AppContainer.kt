package io.github.bgaurav7.edgekernel.demo.di

import android.content.Context
import io.github.bgaurav7.edgekernel.ai.litertlm.LiteRtLmConnectorFactory
import io.github.bgaurav7.edgekernel.demo.data.connector.ModelNotStagedException
import io.github.bgaurav7.edgekernel.demo.data.connector.ModelPathResolver
import io.github.bgaurav7.edgekernel.demo.data.DemoUserContextStore
import io.github.bgaurav7.edgekernel.demo.data.repository.ChatRepository
import io.github.bgaurav7.edgekernel.demo.data.repository.ChatRepositoryImpl
import io.github.bgaurav7.edgekernel.demo.domain.plugins.EchoPlugin
import io.github.bgaurav7.edgekernel.demo.presentation.chat.ChatViewModel
import io.github.bgaurav7.edgekernel.demo.presentation.info.InfoViewModel
import io.github.bgaurav7.edgekernel.demo.presentation.settings.SettingsViewModel
import io.github.bgaurav7.edgekernel.Kernel

class AppContainer(context: Context) {

    private val appContext = context.applicationContext
    private val modelPath = stagedModelPath(appContext)
    private val chatConnector = LiteRtLmConnectorFactory.chatCompletion(modelPath)

    private val kernel = Kernel.builder()
        .withChatCompletion(chatConnector)
        .withEmbeddings(LiteRtLmConnectorFactory.embedding(modelPath))
        .withPlugin(EchoPlugin.plugin)
        .build()

    val chatRepository: ChatRepository = ChatRepositoryImpl(
        kernel = kernel,
        userContextStore = DemoUserContextStore(appContext),
    )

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
