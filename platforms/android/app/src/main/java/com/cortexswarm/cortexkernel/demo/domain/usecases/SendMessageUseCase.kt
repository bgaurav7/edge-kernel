package com.cortexswarm.cortexkernel.demo.domain.usecases

import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository

class SendMessageUseCase(
    private val repository: ChatRepository,
) {
    suspend operator fun invoke(text: String) = repository.sendMessage(text)
}
