package io.github.bgaurav7.edgekernel.sample.di

import android.content.Context
import io.github.bgaurav7.edgekernel.ai.litertlm.LiteRtLmConnectorFactory
import io.github.bgaurav7.edgekernel.sample.data.connector.ModelNotStagedException
import io.github.bgaurav7.edgekernel.sample.data.connector.ModelPathResolver
import io.github.bgaurav7.edgekernel.sample.data.SampleUserContextStore
import io.github.bgaurav7.edgekernel.sample.data.repository.ChatRepository
import io.github.bgaurav7.edgekernel.sample.data.repository.ChatRepositoryImpl
import io.github.bgaurav7.edgekernel.sample.domain.plugins.EchoPlugin
import io.github.bgaurav7.edgekernel.sample.presentation.chat.ChatViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.info.InfoViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.settings.SettingsViewModel
import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.connectors.ChatCompletionConnector
import io.github.bgaurav7.edgekernel.core.ai.AiAccelerator
import io.github.bgaurav7.edgekernel.core.ai.AiHistoryOverflowPolicy
import io.github.bgaurav7.edgekernel.core.ai.AiSettings
import io.github.bgaurav7.edgekernel.lab.RunHistory
import java.io.File
import io.github.bgaurav7.edgekernel.core.ai.litertlm.LiteRtLm
import io.github.bgaurav7.edgekernel.core.runtime.EdgeKernelRuntime
import io.github.bgaurav7.edgekernel.runtime.AgentThread
import io.github.bgaurav7.edgekernel.sample.data.ChatThread

class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext
    private val modelPath = stagedModelPath(appContext)
    val chatConnector = LiteRtLmConnectorFactory.chatCompletion(modelPath)

    private val embedding = LiteRtLmConnectorFactory.embedding(modelPath)

    // Each chat conversation is an AgentThread; its kernel talks through that thread's session.
    private fun newChatThread(): ChatThread {
        LiteRtLmConnectorFactory.ensureNativeLibrariesLoaded()
        val thread = AgentThread(EdgeKernelRuntime.getRuntime(), modelPath)
        // shortcut: these repeat the factory's private defaults, until core offers a session overload.
        val settings = AiSettings(modelPath).apply {
            accelerator = AiAccelerator.AUTO
            waitTimeoutSeconds = 120
            historyOverflowPolicy = AiHistoryOverflowPolicy.ROLLING_WINDOW
        }
        val kernel = Kernel.builder()
            .withChatCompletion(LiteRtLm.makeChatCompletion(thread.session, settings) as ChatCompletionConnector)
            .withEmbeddings(embedding)
            .withPlugin(EchoPlugin.plugin)
            .build()
        return ChatThread(thread, kernel)
    }

    // Vision and audio need their encoders switched on, which the factory connector leaves off. One session,
    // built on first use so the model is not loaded until a media screen asks.
    // shortcut: CPU encoders run anywhere, including the emulator; try GPU for vision on a real phone.
    val mediaConnector: ChatCompletionConnector by lazy {
        LiteRtLmConnectorFactory.ensureNativeLibrariesLoaded()
        val thread = AgentThread(EdgeKernelRuntime.getRuntime(), modelPath)
        val settings = AiSettings(modelPath).apply {
            accelerator = AiAccelerator.AUTO
            waitTimeoutSeconds = 120
            historyOverflowPolicy = AiHistoryOverflowPolicy.ROLLING_WINDOW
            enableVision = true
            enableAudio = true
            visionAccelerator = AiAccelerator.CPU
            audioAccelerator = AiAccelerator.CPU
        }
        LiteRtLm.makeChatCompletion(thread.session, settings) as ChatCompletionConnector
    }

    // A fresh session on one accelerator, for the Backends screen. Building it does not fail when the accelerator is
    // missing; the first generation does, and the screen shows that as "unavailable".
    fun connectorFor(accelerator: AiAccelerator): ChatCompletionConnector {
        LiteRtLmConnectorFactory.ensureNativeLibrariesLoaded()
        val thread = AgentThread(EdgeKernelRuntime.getRuntime(), modelPath)
        val settings = AiSettings(modelPath).apply {
            this.accelerator = accelerator
            allowFallback = accelerator == AiAccelerator.AUTO // a named backend that cannot run must fail, not quietly run on another one
            waitTimeoutSeconds = 120
            historyOverflowPolicy = AiHistoryOverflowPolicy.ROLLING_WINDOW
        }
        return LiteRtLm.makeChatCompletion(thread.session, settings) as? ChatCompletionConnector
            ?: throw IllegalStateException("${accelerator.name} is not available on this device")
    }

    /** Where EdgeMMEval is staged by hand: metadata.jsonl at the top, images/ and audio/ beside it. */
    val evalDir: File = File(appContext.filesDir, "edgemmeval")

    val history = RunHistory(File(appContext.filesDir, "lab-runs"))

    val chatRepository: ChatRepository = ChatRepositoryImpl(
        newThread = ::newChatThread,
        userContextStore = SampleUserContextStore(appContext),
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
