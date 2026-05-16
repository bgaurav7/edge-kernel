package com.cortexswarm.cortexkernel.demo.domain.models

data class PluginSummary(
    val name: String,
    val description: String,
    val isEnabled: Boolean,
    val functions: List<FunctionSummary>,
)
