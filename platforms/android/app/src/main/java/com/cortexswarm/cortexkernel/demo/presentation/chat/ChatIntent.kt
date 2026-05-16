package com.cortexswarm.cortexkernel.demo.presentation.chat

sealed interface ChatIntent {
    data class Send(val text: String) : ChatIntent
    data object Clear : ChatIntent
    data object DismissError : ChatIntent
}
