package com.cortexswarm.cortexkernel.demo.presentation.chat

import com.cortexswarm.cortexkernel.planning.ToolCallRecord

data class ToolCallUiModel(
    val id: String,
    val pluginName: String,
    val functionName: String,
    val arguments: Map<String, String>,
    val result: String,
    val durationMs: Long,
    val success: Boolean,
)

fun ToolCallRecord.toUiModel() = ToolCallUiModel(
    id = call.id,
    pluginName = call.name.substringBefore('.', ""),
    functionName = call.name.substringAfter('.', call.name),
    arguments = call.arguments,
    result = result,
    durationMs = 0, // Not available in SDK record
    success = !result.startsWith("Error:"),
)
