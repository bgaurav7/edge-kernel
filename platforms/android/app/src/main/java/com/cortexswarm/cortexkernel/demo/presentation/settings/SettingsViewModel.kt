package com.cortexswarm.cortexkernel.demo.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.domain.models.PromptTemplateSummary
import com.cortexswarm.cortexkernel.demo.domain.usecases.GetPluginsUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.GetTemplatesUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.SelectTemplateUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.SendMessageUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.SetPluginEnabledUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.UpdateInstructionsUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.UpdateTemplateVariablesUseCase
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
    private val getTemplates: GetTemplatesUseCase,
    private val selectTemplate: SelectTemplateUseCase,
    private val updateTemplateVariables: UpdateTemplateVariablesUseCase,
    private val getPlugins: GetPluginsUseCase,
    private val setPluginEnabledUseCase: SetPluginEnabledUseCase,
    private val repository: ChatRepository,
) : ViewModel() {

    private val showConfirmation = MutableStateFlow(false)
    private val showTemplateApplied = MutableStateFlow(false)
    private val templateError = MutableStateFlow<String?>(null)
    private val refreshPlugins = MutableStateFlow(0)

    private val repositoryState = combine(
        repository.instructions,
        repository.selectedTemplate,
        repository.templateVariables,
        repository.activeTemplate,
    ) { instructions, selected, variables, active ->
        RepositoryTemplateState(instructions, selected, variables, active)
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        combine(repositoryState, showConfirmation, showTemplateApplied, templateError) { a, b, c, d ->
            listOf(a, b, c, d)
        },
        repository.executionPreferences,
        refreshPlugins,
    ) { parts, prefs, _ ->
        @Suppress("UNCHECKED_CAST")
        val repo = parts[0] as RepositoryTemplateState
        val confirmed = parts[1] as Boolean
        val applied = parts[2] as Boolean
        val error = parts[3] as String?
        val preview = repository.renderSelectedTemplatePreview()
        SettingsUiState(
            instructions = repo.instructions,
            showAppliedConfirmation = confirmed,
            templates = getTemplates(),
            selectedTemplate = repo.selected,
            activeTemplate = repo.active,
            templateVariables = repo.variables,
            renderedPreview = preview.text,
            previewHasUnresolvedPlaceholders = preview.hasUnresolvedPlaceholders,
            showTemplateAppliedConfirmation = applied,
            templateError = error,
            isStreamingEnabled = prefs.isStreamingEnabled,
            maxToolIterations = prefs.maxToolIterations,
            toolChoiceMode = prefs.toolChoiceMode,
            isJsonModeEnabled = prefs.isJsonModeEnabled,
            showThinking = prefs.showThinking,
            showDiagnostics = prefs.showDiagnostics,
            modelInfo = repository.getModelInfo(),
            plugins = getPlugins(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(templates = getTemplates()),
    )

    fun applyInstructions(text: String) {
        updateInstructions(text)
        showConfirmation.update { true }
    }

    fun dismissConfirmation() {
        showConfirmation.update { false }
    }

    fun onSelectTemplate(template: PromptTemplateSummary?) {
        templateError.value = null
        try {
            selectTemplate(template?.id)
        } catch (e: IllegalArgumentException) {
            templateError.value = e.message
        }
    }

    fun setVariable(key: String, value: String) {
        templateError.value = null
        updateTemplateVariables(mapOf(key to value))
    }

    fun applyTemplate() {
        templateError.value = null
        try {
            repository.applyActiveTemplate()
            showTemplateApplied.update { true }
        } catch (e: IllegalStateException) {
            templateError.value = e.message
        }
    }

    fun sendTemplatePrompt() {
        templateError.value = null
        val preview = uiState.value.renderedPreview
        if (preview.isBlank()) {
            templateError.value = "Rendered prompt is empty"
            return
        }
        if (uiState.value.previewHasUnresolvedPlaceholders) {
            templateError.value = "Fill all template variables before sending"
            return
        }
        viewModelScope.launch {
            sendMessage(preview)
            showTemplateApplied.update { true }
        }
    }

    fun dismissTemplateApplied() {
        showTemplateApplied.update { false }
    }

    fun dismissTemplateError() {
        templateError.value = null
    }

    fun setStreamingEnabled(enabled: Boolean) {
        repository.setStreamingEnabled(enabled)
    }

    fun setMaxToolIterations(value: Int) {
        repository.setMaxToolIterations(value)
    }

    fun setToolChoiceMode(mode: com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolChoiceMode) {
        repository.setToolChoiceMode(mode)
    }

    fun setJsonModeEnabled(enabled: Boolean) {
        repository.setJsonModeEnabled(enabled)
    }

    fun setShowThinking(enabled: Boolean) {
        repository.setShowThinking(enabled)
    }

    fun setShowDiagnostics(enabled: Boolean) {
        repository.setShowDiagnostics(enabled)
    }

    fun setPluginEnabled(pluginName: String, enabled: Boolean) {
        setPluginEnabledUseCase(pluginName, enabled)
        refreshPlugins.update { it + 1 }
    }

    private data class RepositoryTemplateState(
        val instructions: String,
        val selected: PromptTemplateSummary?,
        val variables: Map<String, String>,
        val active: PromptTemplateSummary?,
    )
}
