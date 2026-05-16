package com.cortexswarm.cortexkernel.demo.domain

import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepositoryImpl
import com.cortexswarm.cortexkernel.demo.domain.models.ChatMessage
import com.cortexswarm.cortexkernel.demo.domain.models.MessageRole
import com.cortexswarm.cortexkernel.demo.domain.models.ModelInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeChatRepository : ChatRepository {
    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    override val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    override val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    override val error: StateFlow<String?> = _error.asStateFlow()

    private val _instructions = MutableStateFlow(ChatRepositoryImpl.DEFAULT_INSTRUCTIONS)
    override val instructions: StateFlow<String> = _instructions.asStateFlow()

    var sendMessageCalls = 0
    var clearCalls = 0
    var updateInstructionsCalls = 0

    override suspend fun sendMessage(text: String) {
        sendMessageCalls++
        _messages.value += ChatMessage(role = MessageRole.User, text = text)
    }

    override fun clear() {
        clearCalls++
        _messages.value = emptyList()
    }

    override fun updateInstructions(text: String) {
        updateInstructionsCalls++
        _instructions.value = text
        clear()
    }

    override fun getModelInfo(): ModelInfo = ModelInfo(
        connectorName = "Fake",
        modelId = "fake-1",
        turnCount = _messages.value.count { it.role == MessageRole.Assistant },
    )

    override fun dismissError() {
        _error.value = null
    }
}
