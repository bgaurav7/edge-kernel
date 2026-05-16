package com.cortexswarm.cortexkernel.demo.presentation.chat

import com.cortexswarm.cortexkernel.demo.domain.models.ToolCallTimelineEntry

data class ToolCallUiModel(
    val id: String,
    val pluginName: String,
    val functionName: String,
    val arguments: Map<String, String>,
    val result: String,
    val durationMs: Long,
    val success: Boolean,
)

fun ToolCallTimelineEntry.toUiModel() = ToolCallUiModel(
    id = id,
    pluginName = pluginName,
    functionName = functionName,
    arguments = arguments,
    result = result,
    durationMs = durationMs,
    success = success,
)
