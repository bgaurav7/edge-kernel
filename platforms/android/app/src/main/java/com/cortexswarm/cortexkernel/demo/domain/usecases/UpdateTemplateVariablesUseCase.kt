package com.cortexswarm.cortexkernel.demo.domain.usecases

import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.domain.models.RenderedTemplatePreview

class UpdateTemplateVariablesUseCase(
    private val repository: ChatRepository,
) {
    operator fun invoke(values: Map<String, String>): RenderedTemplatePreview =
        repository.updateTemplateVariables(values)
}
