package com.cortexswarm.cortexkernel.demo.data.repository

import com.cortexswarm.cortexkernel.demo.domain.models.ChatMessage
import com.cortexswarm.cortexkernel.demo.domain.models.ModelInfo
import kotlinx.coroutines.flow.StateFlow

interface ChatRepository {
    val messages: StateFlow<List<ChatMessage>>
    val isLoading: StateFlow<Boolean>
    val error: StateFlow<String?>
    val instructions: StateFlow<String>

    suspend fun sendMessage(text: String)
    fun clear()
    fun updateInstructions(text: String)
    fun getModelInfo(): ModelInfo
    fun dismissError()
}
