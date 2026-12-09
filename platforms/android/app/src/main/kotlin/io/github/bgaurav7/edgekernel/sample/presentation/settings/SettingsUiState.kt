package io.github.bgaurav7.edgekernel.sample.presentation.settings

import io.github.bgaurav7.edgekernel.sample.domain.PluginSummary
import io.github.bgaurav7.edgekernel.sample.domain.PromptTemplateSummary

data class SettingsUiState(
    val instructions: String = "",
    val showAppliedConfirmation: Boolean = false,
    val templates: List<PromptTemplateSummary> = emptyList(),
    val selectedTemplate: PromptTemplateSummary? = null,
    val activeTemplate: PromptTemplateSummary? = null,
    val templateVariables: Map<String, String> = emptyMap(),
    val renderedPreview: String = "",
    val previewHasUnresolvedPlaceholders: Boolean = false,
    val showTemplateAppliedConfirmation: Boolean = false,
    val templateError: String? = null,
    val isStreamingEnabled: Boolean = true,
    val maxToolIterations: Int = 10,
    val toolChoiceMode: io.github.bgaurav7.edgekernel.connectors.ToolChoiceMode = io.github.bgaurav7.edgekernel.connectors.ToolChoiceMode.AUTO,
    val isJsonModeEnabled: Boolean = false,
    val showThinking: Boolean = true,
    val showDiagnostics: Boolean = true,
    val modelInfo: io.github.bgaurav7.edgekernel.connectors.ModelInfo? = null,
    val plugins: List<PluginSummary> = emptyList(),
    val savedUserContext: String = "",
    val memoryStatusMessage: String? = null,
)
