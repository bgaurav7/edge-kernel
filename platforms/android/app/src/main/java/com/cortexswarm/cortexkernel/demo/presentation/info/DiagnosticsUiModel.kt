package com.cortexswarm.cortexkernel.demo.presentation.info

import com.cortexswarm.cortexkernel.demo.domain.models.ModelInfo
import com.cortexswarm.cortexkernel.demo.domain.models.TurnDiagnostics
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
    val connectorName: String,
    val modelId: String,
    val modelName: String,
    val modelFamily: String,
    val backend: String,
    val contextWindow: Int,
    val supportedModalities: List<String>,
    val turnCount: Int,
)

fun ModelInfo.toUiModel() = ModelInfoUiModel(
    connectorName = connectorName,
    modelId = modelId,
    modelName = modelName,
    modelFamily = modelFamily,
    backend = backend,
    contextWindow = contextWindow,
    supportedModalities = supportedModalities,
    turnCount = turnCount,
)

fun TurnDiagnostics.toUsageUiModel() = UsageUiModel(
    promptTokens = promptTokens,
    completionTokens = completionTokens,
    totalTokens = totalTokens,
)

fun TurnDiagnostics.toTimingUiModel() = TimingUiModel(executionMs = executionMs)

fun TurnDiagnostics.toolCallsUi(): List<ToolCallUiModel> = toolCalls.map { it.toUiModel() }
