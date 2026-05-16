package com.cortexswarm.cortexkernel.demo.domain.models

data class ToolCallTimelineEntry(
    val id: String,
    val pluginName: String,
    val functionName: String,
    val arguments: Map<String, String>,
    val result: String,
    val durationMs: Long,
    val success: Boolean,
)
