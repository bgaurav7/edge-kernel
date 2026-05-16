package com.cortexswarm.cortexkernel.demo.presentation.settings

import com.cortexswarm.cortexkernel.templates.KernelPromptTemplate

data class SettingsUiState(
    val instructions: String = "",
    val showAppliedConfirmation: Boolean = false,
    val templates: List<KernelPromptTemplate> = emptyList(),
    val selectedTemplate: KernelPromptTemplate? = null,
    val templateVariables: Map<String, String> = emptyMap(),
    val renderedPreview: String = "",
    val showTemplateSentConfirmation: Boolean = false,
)
