package com.cortexswarm.cortexkernel.demo.domain.models

data class PromptTemplateSummary(
    val id: String,
    val name: String,
    val variableNames: List<String>,
)
