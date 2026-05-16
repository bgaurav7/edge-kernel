package com.cortexswarm.cortexkernel.demo.presentation.info

import com.cortexswarm.cortexkernel.demo.domain.models.FunctionInvocationResult
import com.cortexswarm.cortexkernel.demo.domain.models.PluginSummary

data class InfoUiState(
    val connectorName: String = "",
    val modelId: String = "",
    val turnCount: Int = 0,
    val plugins: List<PluginSummary> = emptyList(),
    val selectedPluginName: String? = null,
    val selectedFunctionName: String? = null,
    val argumentValues: Map<String, String> = emptyMap(),
    val lastResult: FunctionInvocationResult? = null,
    val lastInvoked: String? = null,
    val pluginError: String? = null,
    val isInvoking: Boolean = false,
)
