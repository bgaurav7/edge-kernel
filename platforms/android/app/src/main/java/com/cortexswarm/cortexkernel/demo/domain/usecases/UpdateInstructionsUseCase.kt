package com.cortexswarm.cortexkernel.demo.domain.usecases

import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository

class UpdateInstructionsUseCase(
    private val repository: ChatRepository,
) {
    operator fun invoke(text: String) = repository.updateInstructions(text)
}
