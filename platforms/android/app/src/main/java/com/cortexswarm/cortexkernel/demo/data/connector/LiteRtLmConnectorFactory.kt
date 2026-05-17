package com.cortexswarm.cortexkernel.demo.data.connector

import android.content.Context
import com.cortexswarm.com.cortexswarm.cortexkernel.ai.litertlm.LiteRtLmAccelerator
import com.cortexswarm.com.cortexswarm.cortexkernel.ai.litertlm.LiteRtLmChatCompletion
import com.cortexswarm.com.cortexswarm.cortexkernel.ai.litertlm.LiteRtLmEmbedding
import com.cortexswarm.com.cortexswarm.cortexkernel.ai.litertlm.LiteRtLmHistoryOverflowPolicy
import com.cortexswarm.com.cortexswarm.cortexkernel.ai.litertlm.LiteRtLmSettings

object LiteRtLmConnectorFactory {

    @Volatile
    private var chatEngine: LiteRtLmChatCompletion? = null

    @Volatile
    private var embeddingEngine: LiteRtLmEmbedding? = null

    fun requireModelStaged(context: Context, relativePath: String = ModelPathResolver.DEFAULT_MODEL_RELATIVE) {
        if (!ModelPathResolver.exists(context, relativePath)) {
            throw ModelNotStagedException(relativePath)
        }
    }

    fun chatCompletion(context: Context): LiteRtLmChatCompletion {
        chatEngine?.let { return it }
        synchronized(this) {
            chatEngine?.let { return it }
            requireModelStaged(context)
            val modelPath = ModelPathResolver.resolve(context)
            val settings = liteRtLmSettings(modelPath)
            return LiteRtLmChatCompletion(modelPath, settings).also { chatEngine = it }
        }
    }

    fun embedding(context: Context): LiteRtLmEmbedding {
        embeddingEngine?.let { return it }
        synchronized(this) {
            embeddingEngine?.let { return it }
            requireModelStaged(context)
            val modelPath = ModelPathResolver.resolve(context)
            val settings = liteRtLmSettings(modelPath)
            return LiteRtLmEmbedding(modelPath, settings).also { embeddingEngine = it }
        }
    }

    private fun liteRtLmSettings(modelPath: String): LiteRtLmSettings {
        val settings = LiteRtLmSettings(modelPath)
        settings.accelerator = LiteRtLmAccelerator.AUTO
        settings.waitTimeoutSeconds = 120
        settings.historyOverflowPolicy = LiteRtLmHistoryOverflowPolicy.ROLLING_WINDOW
        return settings
    }
}
