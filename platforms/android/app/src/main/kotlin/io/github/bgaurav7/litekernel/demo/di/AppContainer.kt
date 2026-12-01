package io.github.bgaurav7.litekernel.demo.di

import android.content.Context
import io.github.bgaurav7.litekernel.ai.litertlm.LiteRtLmConnectorFactory
import io.github.bgaurav7.litekernel.demo.data.connector.ModelNotStagedException
import io.github.bgaurav7.litekernel.demo.data.connector.ModelPathResolver
import io.github.bgaurav7.litekernel.demo.data.DemoUserContextStore
import io.github.bgaurav7.litekernel.demo.data.repository.ChatRepository
import io.github.bgaurav7.litekernel.demo.data.repository.ChatRepositoryImpl
import io.github.bgaurav7.litekernel.demo.domain.plugins.EchoPlugin
import io.github.bgaurav7.litekernel.demo.presentation.chat.ChatViewModel
import io.github.bgaurav7.litekernel.demo.presentation.info.InfoViewModel
import io.github.bgaurav7.litekernel.demo.presentation.settings.SettingsViewModel
import io.github.bgaurav7.litekernel.Kernel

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
