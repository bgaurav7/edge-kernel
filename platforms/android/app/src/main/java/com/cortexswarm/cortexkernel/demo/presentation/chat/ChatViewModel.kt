package com.cortexswarm.cortexkernel.demo.presentation.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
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
    private val repository: ChatRepository,
) : ViewModel() {

    val uiState: StateFlow<ChatUiState> = combine(
        repository.messages,
        repository.isLoading,
        repository.error,
        repository.isStreamingEnabled,
    ) { messages, isLoading, error, streamingEnabled ->
        val isStreaming = messages.any { it.isStreaming }
        ChatUiState(
            messages = messages.map { it.toUiModel() },
            isLoading = isLoading,
            error = error,
            canSend = !isLoading,
            isStreamingEnabled = streamingEnabled,
            canStop = isLoading && streamingEnabled && isStreaming,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ChatUiState(),
    )

    fun onIntent(intent: ChatIntent) {
        when (intent) {
            is ChatIntent.Send -> viewModelScope.launch { sendMessage(intent.text) }
            ChatIntent.Clear -> clearChat()
            ChatIntent.StopGeneration -> repository.stopGeneration()
            ChatIntent.DismissError -> repository.dismissError()
        }
    }
}
