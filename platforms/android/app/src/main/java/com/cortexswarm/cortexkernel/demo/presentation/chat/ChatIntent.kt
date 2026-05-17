package com.cortexswarm.cortexkernel.demo.presentation.chat

sealed interface ChatIntent {
    data class Send(val text: String) : ChatIntent
    data class SendImage(val imageData: ByteArray, val mimeType: String, val prompt: String) : ChatIntent
    data object Clear : ChatIntent
    data object StopGeneration : ChatIntent
    data object DismissError : ChatIntent
}
