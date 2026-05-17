package com.cortexswarm.cortexkernel.demo.presentation.info

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ModelInfo
import com.cortexswarm.cortexkernel.diagnostics.AgentDiagnostics
import com.cortexswarm.cortexkernel.demo.presentation.chat.ToolCallUiModel
import com.cortexswarm.cortexkernel.demo.presentation.chat.toUiModel

data class UsageUiModel(
    val promptTokens: Int,
    val completionTokens: Int,
    val totalTokens: Int,
)

data class TimingUiModel(
    val executionMs: Long,
)

data class ModelInfoUiModel(
    val modelId: String,
    val modelName: String,
    val attributes: Map<String, String>,
)

fun ModelInfo.toUiModel() = ModelInfoUiModel(
    modelId = modelId,
    modelName = displayName ?: modelId,
    attributes = attributes,
)

fun AgentDiagnostics.toUsageUiModel() = UsageUiModel(
    promptTokens = usage?.promptTokens ?: 0,
    completionTokens = usage?.completionTokens ?: 0,
    totalTokens = usage?.totalTokens ?: 0,
)

fun AgentDiagnostics.toTimingUiModel() = TimingUiModel(executionMs = timings?.totalMs ?: 0L)

fun AgentDiagnostics.toolCallsUi(): List<ToolCallUiModel> = toolCalls.map { it.toUiModel() }
