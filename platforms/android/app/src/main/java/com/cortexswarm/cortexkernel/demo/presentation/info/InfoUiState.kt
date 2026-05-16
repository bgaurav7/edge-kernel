package com.cortexswarm.cortexkernel.demo.presentation.info

import com.cortexswarm.cortexkernel.demo.domain.models.FunctionInvocationResult
import com.cortexswarm.cortexkernel.demo.domain.models.PluginSummary
import com.cortexswarm.cortexkernel.demo.presentation.chat.ToolCallUiModel

data class InfoUiState(
    val modelInfo: ModelInfoUiModel? = null,
    val usage: UsageUiModel? = null,
    val timing: TimingUiModel? = null,
    val thinkingContent: String? = null,
    val toolCalls: List<ToolCallUiModel> = emptyList(),
    val showDiagnostics: Boolean = true,
    val plugins: List<PluginSummary> = emptyList(),
    val selectedPluginName: String? = null,
    val selectedFunctionName: String? = null,
    val argumentValues: Map<String, String> = emptyMap(),
    val lastResult: FunctionInvocationResult? = null,
    val lastInvoked: String? = null,
    val pluginError: String? = null,
    val isInvoking: Boolean = false,
)
