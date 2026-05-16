package com.cortexswarm.cortexkernel.demo.domain.usecases

import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.domain.models.PromptTemplateSummary

class SelectTemplateUseCase(
    private val repository: ChatRepository,
) {
    operator fun invoke(templateId: String?): PromptTemplateSummary? {
        repository.selectTemplate(templateId)
        return repository.getSelectedTemplate()
    }
}
