package com.cortexswarm.cortexkernel.demo.presentation.settings

import com.cortexswarm.cortexkernel.demo.domain.PluginSummary
import com.cortexswarm.cortexkernel.demo.domain.PromptTemplateSummary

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
    val toolChoiceMode: com.cortexswarm.cortexkernel.connectors.ToolChoiceMode = com.cortexswarm.cortexkernel.connectors.ToolChoiceMode.AUTO,
    val isJsonModeEnabled: Boolean = false,
    val showThinking: Boolean = true,
    val showDiagnostics: Boolean = true,
    val modelInfo: com.cortexswarm.cortexkernel.connectors.ModelInfo? = null,
    val plugins: List<PluginSummary> = emptyList(),
    val savedUserContext: String = "",
    val memoryStatusMessage: String? = null,
)
