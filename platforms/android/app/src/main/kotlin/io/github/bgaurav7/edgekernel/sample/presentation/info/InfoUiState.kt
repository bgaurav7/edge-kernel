package io.github.bgaurav7.edgekernel.sample.presentation.info

import io.github.bgaurav7.edgekernel.connectors.ModelInfo
import io.github.bgaurav7.edgekernel.diagnostics.AgentDiagnostics
import io.github.bgaurav7.edgekernel.sample.domain.FunctionInvocationResult
import io.github.bgaurav7.edgekernel.sample.domain.PluginSummary
import io.github.bgaurav7.edgekernel.sample.presentation.chat.ToolCallUi
import io.github.bgaurav7.edgekernel.sample.presentation.chat.toUiModel

data class InfoUiState(
    val modelInfo: ModelInfoUi? = null,
    val usage: UsageUi? = null,
    val timing: TimingUi? = null,
    val thinkingContent: String? = null,
    val toolCalls: List<ToolCallUi> = emptyList(),
    val showDiagnostics: Boolean = true,
    val plugins: List<PluginSummary> = emptyList(),
    val selectedPluginName: String? = null,
    val selectedFunctionName: String? = null,
    val argumentValues: Map<String, String> = emptyMap(),
    val lastResult: FunctionInvocationResult? = null,
    val lastInvoked: String? = null,
    val pluginError: String? = null,
    val isInvoking: Boolean = false,
    val embeddingSampleText: String = "EdgeKernel semantic search",
    val embeddingPreview: String? = null,
    val isGeneratingEmbedding: Boolean = false,
    val embeddingError: String? = null,
)

data class UsageUi(
    val promptTokens: Int,
    val completionTokens: Int,
    val totalTokens: Int,
)

data class TimingUi(
    val executionMs: Long,
)

data class ModelInfoUi(
    val modelId: String,
    val modelName: String,
    val attributes: Map<String, String>,
)

fun ModelInfo.toUiModel() = ModelInfoUi(
    modelId = modelId,
    modelName = displayName ?: modelId,
    attributes = attributes,
)

fun AgentDiagnostics.toUsageUi() = UsageUi(
    promptTokens = usage?.promptTokens ?: 0,
    completionTokens = usage?.completionTokens ?: 0,
    totalTokens = usage?.totalTokens ?: 0,
)

fun AgentDiagnostics.toTimingUi() = TimingUi(executionMs = timings?.totalMs ?: 0L)

fun AgentDiagnostics.toolCallsUi(): List<ToolCallUi> = toolCalls.map { it.toUiModel() }
