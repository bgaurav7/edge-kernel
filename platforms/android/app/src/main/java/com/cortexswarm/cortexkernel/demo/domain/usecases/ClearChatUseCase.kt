package com.cortexswarm.cortexkernel.demo.domain.usecases

import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository

class ClearChatUseCase(
    private val repository: ChatRepository,
) {
    operator fun invoke() = repository.clear()
}
