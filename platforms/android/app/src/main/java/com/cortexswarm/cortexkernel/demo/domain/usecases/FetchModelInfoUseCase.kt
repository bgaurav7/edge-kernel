package com.cortexswarm.cortexkernel.demo.domain.usecases

import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ModelInfo

class FetchModelInfoUseCase(
    private val repository: ChatRepository,
) {
    operator fun invoke(): ModelInfo = repository.getModelInfo()
}
