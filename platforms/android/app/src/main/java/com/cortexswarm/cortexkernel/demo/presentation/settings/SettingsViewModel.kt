package com.cortexswarm.cortexkernel.demo.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.domain.templates.BuiltInTemplates
import com.cortexswarm.cortexkernel.demo.domain.usecases.SendMessageUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.UpdateInstructionsUseCase
import com.cortexswarm.cortexkernel.templates.KernelPromptTemplate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val updateInstructions: UpdateInstructionsUseCase,
    private val sendMessage: SendMessageUseCase,
    repository: ChatRepository,
) : ViewModel() {

    private val showConfirmation = MutableStateFlow(false)
    private val selectedTemplate = MutableStateFlow<KernelPromptTemplate?>(null)
    private val templateVariables = MutableStateFlow<Map<String, String>>(emptyMap())
    private val showTemplateSent = MutableStateFlow(false)

    val uiState: StateFlow<SettingsUiState> = combine(
        repository.instructions,
        showConfirmation,
        selectedTemplate,
        templateVariables,
        showTemplateSent,
    ) { instructions, confirmed, template, variables, sent ->
        SettingsUiState(
            instructions = instructions,
            showAppliedConfirmation = confirmed,
            templates = BuiltInTemplates.all,
            selectedTemplate = template,
            templateVariables = variables,
            renderedPreview = template?.render(variables) ?: "",
            showTemplateSentConfirmation = sent,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(templates = BuiltInTemplates.all),
    )

    fun applyInstructions(text: String) {
        updateInstructions(text)
        showConfirmation.update { true }
    }

    fun dismissConfirmation() {
        showConfirmation.update { false }
    }

    fun selectTemplate(template: KernelPromptTemplate?) {
        selectedTemplate.value = template
        templateVariables.value = template?.variables?.associateWith { "" } ?: emptyMap()
        showTemplateSent.value = false
    }

    fun setVariable(key: String, value: String) {
        templateVariables.update { it + (key to value) }
    }

    fun sendTemplatePrompt() {
        val template = selectedTemplate.value ?: return
        val rendered = template.render(templateVariables.value)
        if (rendered.isBlank()) return
        viewModelScope.launch {
            sendMessage(rendered)
            showTemplateSent.value = true
        }
    }

    fun dismissTemplateSent() {
        showTemplateSent.value = false
    }
}
