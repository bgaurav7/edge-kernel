package com.cortexswarm.cortexkernel.connectors

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Common convenience extensions for Core DTOs.
 */

fun jsonDecoding(): ConstrainedDecoding =
    ConstrainedDecoding(ConstraintType.JSON_SCHEMA, "{}")

fun schemaDecoding(schema: String): ConstrainedDecoding =
    ConstrainedDecoding(ConstraintType.JSON_SCHEMA, schema)

fun regexDecoding(pattern: String): ConstrainedDecoding =
    ConstrainedDecoding(ConstraintType.REGEX, pattern)

fun autoToolChoice(): ToolChoice =
    ToolChoice(ToolChoiceMode.AUTO)

fun noToolChoice(): ToolChoice =
    ToolChoice(ToolChoiceMode.NONE)

fun specificToolChoice(name: String): ToolChoice {
    val tc = ToolChoice(ToolChoiceMode.REQUIRED)
    tc.forcedToolName = name
    return tc
}

fun defaultExecutionSettings(): ExecutionSettings =
    ExecutionSettings(0.7f, 1000, 1.0f, emptyList(), 1, emptyList())

// Compatibility helpers for tests
val InferenceResult.thinkingContent: String?
    get() = metadata["thinking"]

val StreamChunk.thinkingDelta: String?
    get() = metadata["thinking_delta"]

val StreamChunk.isFinal: Boolean
    get() = finishReason != null

operator fun TokenUsage.plus(other: TokenUsage): TokenUsage =
    TokenUsage(
        this.promptTokens + other.promptTokens,
        this.completionTokens + other.completionTokens,
        this.totalTokens + other.totalTokens
    )

// Add textContent alias if tests expect it
val ChatMessage.textContent: String
    get() = parts.filter { it.type == ContentPartType.TEXT }.joinToString("") { it.text ?: "" }

val InferenceResult.textContent: String get() = text
val StreamChunk.textContent: String get() = text

// Helper for tests to create InferenceResult with usage
fun makeInferenceResult(
    text: String,
    finishReason: FinishReason = FinishReason.STOP,
    toolCalls: List<ToolCall> = emptyList(),
    usage: TokenUsage? = null,
    metadata: Map<String, String> = emptyMap()
): InferenceResult {
    val res = InferenceResult(text, finishReason, toolCalls, metadata)
    res.usage = usage
    return res
}
