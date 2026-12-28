package io.github.bgaurav7.edgekernel.sample.data.repository

import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.connectors.ChatMessage
import io.github.bgaurav7.edgekernel.connectors.ContentPartType
import io.github.bgaurav7.edgekernel.connectors.ExecutionSettings
import io.github.bgaurav7.edgekernel.connectors.FinishReason
import io.github.bgaurav7.edgekernel.connectors.InferenceResult
import io.github.bgaurav7.edgekernel.connectors.MetadataKeys
import io.github.bgaurav7.edgekernel.connectors.MetadataValues
import io.github.bgaurav7.edgekernel.connectors.ModelInfo
import io.github.bgaurav7.edgekernel.connectors.StreamChunk
import io.github.bgaurav7.edgekernel.connectors.StreamingListener
import io.github.bgaurav7.edgekernel.connectors.makeInferenceResult
import io.github.bgaurav7.edgekernel.core.runtime.InferenceRuntime
import io.github.bgaurav7.edgekernel.core.runtime.InferenceSession
import io.github.bgaurav7.edgekernel.core.runtime.RuntimeDiagnostics
import io.github.bgaurav7.edgekernel.core.runtime.SessionMetadata
import io.github.bgaurav7.edgekernel.core.runtime.SessionOptions
import io.github.bgaurav7.edgekernel.runtime.AgentThread
import io.github.bgaurav7.edgekernel.sample.data.ChatThread
import io.github.bgaurav7.edgekernel.sample.data.UserContextStore
import io.github.bgaurav7.edgekernel.testing.StubChatCompletionConnector
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class SendImageFakeSession : InferenceSession {
    override val id = "send-image"
    override val metadata: SessionMetadata get() = error("not used")
    override fun cancel() {}
    override fun close() {}
}

private class SendImageFakeRuntime : InferenceRuntime {
    override val isInitialized = true
    override val diagnostics: RuntimeDiagnostics get() = error("not used")
    override fun createSession(modelPath: String, options: SessionOptions): InferenceSession =
        SendImageFakeSession()
    override fun cancelAgentScope(scopeTag: String) {}
    override fun getActiveSessionCount() = 0
}

private class SendImageFakeStore : UserContextStore {
    override fun save(note: String) {}
    override fun load(): String? = null
}

/** Vision-capable stub that records the history handed to the model. */
private class VisionStubConnector : StubChatCompletionConnector() {
    val seenHistories = mutableListOf<List<ChatMessage>>()

    override fun runCompletion(
        messages: List<ChatMessage>,
        settings: ExecutionSettings,
    ): InferenceResult {
        seenHistories += messages
        return makeInferenceResult(text = "described")
    }

    override fun runCompletionStreaming(
        messages: List<ChatMessage>,
        settings: ExecutionSettings,
        listener: StreamingListener,
    ) {
        seenHistories += messages
        listener.onChunk(StreamChunk("described", 0, emptyMap()))
        listener.onChunk(StreamChunk("", 1, emptyMap()).apply { finishReason = FinishReason.STOP })
        listener.onComplete(null)
    }

    override fun fetchModelInfo(): ModelInfo =
        ModelInfo("fake-vision", mapOf(MetadataKeys.SUPPORTS_VISION to MetadataValues.VALUE_TRUE))

    override fun fetchModelId(): String = "fake-vision"
    override fun fetchAttributes(): Map<String, String> =
        mapOf(MetadataKeys.SUPPORTS_VISION to MetadataValues.VALUE_TRUE)

    override fun cancel() {}
}

class SendImageTest {
    private fun buildRepo(connector: VisionStubConnector): Pair<ChatRepositoryImpl, MutableList<ChatThread>> {
        val threads = mutableListOf<ChatThread>()
        val repo = ChatRepositoryImpl(
            newThread = {
                ChatThread(
                    AgentThread(SendImageFakeRuntime(), "model"),
                    Kernel.builder().withChatCompletion(connector).build(),
                ).also { threads += it }
            },
            userContextStore = SendImageFakeStore(),
        )
        return repo to threads
    }

    private fun promptCount(history: List<ChatMessage>, prompt: String): Int =
        history.sumOf { msg ->
            msg.parts.count { it.type == ContentPartType.TEXT && it.text == prompt }
        }

    private fun imageCount(history: List<ChatMessage>): Int =
        history.count { msg -> msg.parts.any { it.type == ContentPartType.IMAGE } }

    @Test
    fun `sendImage blocking adds prompt once and image once`() = runTest {
        val connector = VisionStubConnector()
        val (repo, threads) = buildRepo(connector)
        repo.setStreamingEnabled(false)

        repo.sendImage(byteArrayOf(1, 2, 3), "image/png", "Describe this")

        val history = threads[0].thread.history.messages
        assertEquals(1, promptCount(history, "Describe this"))
        assertEquals(1, imageCount(history))
        // The image reached the model in the same request as the prompt.
        assertEquals(1, connector.seenHistories.size)
        assertTrue(connector.seenHistories[0].any { it.parts.any { part -> part.type == ContentPartType.IMAGE } })
        assertEquals(1, promptCount(connector.seenHistories[0], "Describe this"))
        // UI list is unchanged: image placeholder + prompt + assistant reply.
        assertEquals(3, repo.messages.value.size)
    }

    @Test
    fun `sendImage streaming adds prompt once and image once`() = runTest {
        val connector = VisionStubConnector()
        val (repo, threads) = buildRepo(connector)
        repo.setStreamingEnabled(true)

        repo.sendImage(byteArrayOf(4, 5, 6), "image/png", "Describe this")

        val history = threads[0].thread.history.messages
        assertEquals(1, promptCount(history, "Describe this"))
        assertEquals(1, imageCount(history))
        assertEquals(1, connector.seenHistories.size)
        assertTrue(connector.seenHistories[0].any { it.parts.any { part -> part.type == ContentPartType.IMAGE } })
        assertEquals(1, promptCount(connector.seenHistories[0], "Describe this"))
        assertEquals(3, repo.messages.value.size)
    }
}
