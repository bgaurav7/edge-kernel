package com.cortexswarm.cortexkernel.demo.domain.usecases

import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.domain.models.PromptTemplateSummary

class GetTemplatesUseCase(
    private val repository: ChatRepository,
) {
    operator fun invoke(): List<PromptTemplateSummary> = repository.getAvailableTemplates()
}
