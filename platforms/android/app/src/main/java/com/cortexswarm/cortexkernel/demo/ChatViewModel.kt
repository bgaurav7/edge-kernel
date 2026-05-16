package com.cortexswarm.cortexkernel.demo

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cortexswarm.cortexkernel.agents.ChatCompletionAgent
import com.cortexswarm.cortexkernel.history.AuthorRole
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Activity-scoped ViewModel that owns the [ChatCompletionAgent] instance.
 *
 * Shared across ChatFragment (messages), SettingsFragment (instructions), and
 * InfoFragment (diagnostics) via [activityViewModels].
 */
class ChatViewModel : ViewModel() {

    private val stub = StubConnector()
    private val kernel = CortexKernel.builder().addConnector(stub).build()

    private var _instructions = DEFAULT_INSTRUCTIONS
    private var agent = buildAgent()

    private val _messages = MutableLiveData<List<ChatUiMessage>>(emptyList())
    val messages: LiveData<List<ChatUiMessage>> = _messages

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _error = MutableLiveData<String?>(null)
    val error: LiveData<String?> = _error

    val instructions: String get() = _instructions
    val modelId: String get() = StubConnector.MODEL_ID

    fun send(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _isLoading.value == true) return

        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.postValue(true)
            appendMessage(ChatUiMessage(AuthorRole.User, trimmed))
            try {
                val response = agent.invoke(trimmed)
                appendMessage(ChatUiMessage(AuthorRole.Assistant, response.text))
            } catch (e: Exception) {
                appendMessage(ChatUiMessage(AuthorRole.Assistant, "Error: ${e.message}", isError = true))
                _error.postValue(e.message ?: "Unknown error")
            } finally {
                _isLoading.postValue(false)
            }
        }
    }

    fun clear() {
        agent = buildAgent()
        _messages.postValue(emptyList())
        _error.postValue(null)
    }

    fun applyInstructions(text: String) {
        _instructions = text.trim().ifBlank { DEFAULT_INSTRUCTIONS }
        clear()
    }

    private fun appendMessage(msg: ChatUiMessage) {
        _messages.postValue(_messages.value.orEmpty() + msg)
    }

    private fun buildAgent() = ChatCompletionAgent(
        kernel = kernel,
        instructions = _instructions,
    )

    companion object {
        const val DEFAULT_INSTRUCTIONS = "You are a helpful assistant."
    }
}
