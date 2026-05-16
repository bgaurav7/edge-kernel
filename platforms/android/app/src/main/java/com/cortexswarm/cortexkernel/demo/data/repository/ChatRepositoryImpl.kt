package com.cortexswarm.cortexkernel.demo.data.repository

import com.cortexswarm.cortexkernel.agents.ChatCompletionAgent
import com.cortexswarm.cortexkernel.demo.data.connector.StubConnector
import com.cortexswarm.cortexkernel.demo.domain.models.ChatMessage
import com.cortexswarm.cortexkernel.demo.domain.models.MessageRole
import com.cortexswarm.cortexkernel.demo.domain.models.ModelInfo
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

class ChatRepositoryImpl(
    private val kernel: CortexKernel,
    private val connector: StubConnector,
) : ChatRepository {

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    override val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    override val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    override val error: StateFlow<String?> = _error.asStateFlow()

    private val _instructions = MutableStateFlow(DEFAULT_INSTRUCTIONS)
    override val instructions: StateFlow<String> = _instructions.asStateFlow()

    private var agent: ChatCompletionAgent = buildAgent()
    private var lastModelId: String? = StubConnector.MODEL_ID

    override suspend fun sendMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _isLoading.value) return

        _isLoading.value = true
        _error.value = null
        appendMessage(ChatMessage(role = MessageRole.User, text = trimmed))

        try {
            val response = withContext(Dispatchers.IO) {
                agent.invoke(trimmed)
            }
            lastModelId = response.modelId
            appendMessage(ChatMessage(role = MessageRole.Assistant, text = response.text))
        } catch (e: Exception) {
            val message = e.message ?: "Unknown error"
            appendMessage(
                ChatMessage(role = MessageRole.Assistant, text = "Error: $message", isError = true),
            )
            _error.value = message
        } finally {
            _isLoading.value = false
        }
    }

    override fun clear() {
        agent = buildAgent()
        _messages.value = emptyList()
        _error.value = null
    }

    override fun updateInstructions(text: String) {
        _instructions.value = text.trim().ifBlank { DEFAULT_INSTRUCTIONS }
        clear()
    }

    override fun getModelInfo(): ModelInfo = ModelInfo(
        connectorName = StubConnector.CONNECTOR_NAME,
        modelId = lastModelId ?: StubConnector.MODEL_ID,
        turnCount = _messages.value.count { it.role == MessageRole.Assistant && !it.isError },
    )

    override fun dismissError() {
        _error.value = null
    }

    private fun appendMessage(message: ChatMessage) {
        _messages.update { it + message }
    }

    private fun buildAgent() = ChatCompletionAgent(
        kernel = kernel,
        instructions = _instructions.value,
    )

    companion object {
        const val DEFAULT_INSTRUCTIONS = "You are a helpful assistant."
    }
}
