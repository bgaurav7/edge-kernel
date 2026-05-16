package com.cortexswarm.cortexkernel.demo.domain.models

data class TurnDiagnostics(
    val promptTokens: Int,
    val completionTokens: Int,
    val totalTokens: Int,
    val thinkingContent: String?,
    val executionMs: Long,
    val toolCalls: List<ToolCallTimelineEntry>,
    val modelId: String?,
)
