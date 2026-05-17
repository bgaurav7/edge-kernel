package com.cortexswarm.cortexkernel.demo.presentation.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.domain.usecases.CancelGenerationUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.ClearChatUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.SendMessageUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ChatViewModel(
    private val sendMessage: SendMessageUseCase,
    private val clearChat: ClearChatUseCase,
    private val cancelGeneration: CancelGenerationUseCase,
    private val repository: ChatRepository,
) : ViewModel() {

    val uiState: StateFlow<ChatUiState> = combine(
        repository.messages,
        repository.isLoading,
        repository.error,
        repository.executionPreferences,
    ) { messages, isLoading, error, prefs ->
        val isStreaming = messages.any { it.isStreaming }
        ChatUiState(
            messages = messages.map { it.toUiModel(prefs.showThinking) },
            isLoading = isLoading,
            error = error,
            canSend = !isLoading,
            isStreamingEnabled = prefs.isStreamingEnabled,
            canStop = isLoading && (isStreaming || prefs.isStreamingEnabled),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ChatUiState(),
    )

    fun onIntent(intent: ChatIntent) {
        when (intent) {
            is ChatIntent.Send -> viewModelScope.launch { sendMessage(intent.text) }
            is ChatIntent.SendImage -> viewModelScope.launch {
                repository.sendImage(intent.imageData, intent.mimeType, intent.prompt)
            }
            ChatIntent.Clear -> clearChat()
            ChatIntent.StopGeneration -> cancelGeneration()
            ChatIntent.DismissError -> repository.dismissError()
        }
    }
}
