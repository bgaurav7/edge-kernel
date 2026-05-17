@file:Suppress("FunctionName")

package com.cortexswarm.cortexkernel.connectors

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatMessage
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ConstrainedDecoding
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ConstraintType
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ContentPartType
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ExecutionSettings
import com.cortexswarm.com.cortexswarm.cortexkernel.core.FinishReason
import com.cortexswarm.com.cortexswarm.cortexkernel.core.InferenceResult
import com.cortexswarm.com.cortexswarm.cortexkernel.core.StreamChunk
import com.cortexswarm.com.cortexswarm.cortexkernel.core.TokenUsage
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolCall
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolChoice
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolChoiceMode
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolDefinition

// ── ExecutionSettings factory ─────────────────────────────────────────────────

/**
 * Ergonomic factory for [ExecutionSettings] with SDK-friendly defaults.
 *
 * Provides backward-compatible construction using nullable/Double params matching the
 * original CortexKernel API while constructing the canonical Core type.
 *
 * @param temperature  Sampling temperature; 0.0 = deterministic, 1.0+ = creative.
 * @param maxTokens    Max completion tokens; null or 0 means backend default.
 * @param topP         Nucleus-sampling cutoff (1.0 = disabled).
 * @param tools        Tool schemas injected by AutoFunctionCalling.
 * @param toolChoice   Constraints on tool selection (e.g. force specific tool).
 * @param constrainedDecoding JSON schema or regex constraints for the output.
 * @param enableThinking Request chain-of-thought reasoning when the model supports it.
 * @param stopSequences Sequences that terminate generation early.
 * @param candidateCount Number of completion candidates (most on-device backends require 1).
 */
fun ExecutionSettings(
    temperature: Double = 0.0,
    maxTokens: Int? = null,
    topP: Double = 1.0,
    tools: List<ToolDefinition> = emptyList(),
    toolChoice: ToolChoice? = null,
    constrainedDecoding: ConstrainedDecoding? = null,
    enableThinking: Boolean = false,
    stopSequences: List<String> = emptyList(),
    candidateCount: Int = 1,
): ExecutionSettings {
    val s = ExecutionSettings(
        temperature.toFloat(),
        maxTokens ?: 0,
        topP.toFloat(),
        stopSequences,
        candidateCount,
        tools,
    )
    s.toolChoice = toolChoice
    s.constrainedDecoding = constrainedDecoding
    s.enableThinking = enableThinking
    return s
}

/** Convenience factory for JSON-mode [ConstrainedDecoding]. */
fun jsonDecoding(): ConstrainedDecoding =
    ConstrainedDecoding(ConstraintType.JSON_SCHEMA, "{}")

/** Convenience factory for JSON Schema [ConstrainedDecoding]. */
fun schemaDecoding(jsonSchema: String): ConstrainedDecoding =
    ConstrainedDecoding(ConstraintType.JSON_SCHEMA, jsonSchema)

/** Convenience factory for Regex [ConstrainedDecoding]. */
fun regexDecoding(pattern: String): ConstrainedDecoding =
    ConstrainedDecoding(ConstraintType.REGEX, pattern)

/** Convenience factory for AUTO [ToolChoice]. */
fun autoToolChoice(): ToolChoice = ToolChoice(ToolChoiceMode.AUTO)

/** Convenience factory for NONE [ToolChoice]. */
fun noToolChoice(): ToolChoice = ToolChoice(ToolChoiceMode.NONE)

/** Convenience factory for REQUIRED [ToolChoice] forcing a specific tool. */
fun specificToolChoice(name: String): ToolChoice {
    val choice = ToolChoice(ToolChoiceMode.REQUIRED)
    choice.forcedToolName = name
    return choice
}

// ── InferenceResult factory ───────────────────────────────────────────────────

/**
 * Ergonomic factory for [InferenceResult] with SDK-friendly defaults.
 *
 * Automatically infers [FinishReason] from the presence of tool calls when not specified.
 * The [thinkingContent] value is stored in [InferenceResult.metadata] under the
 * `"thinking"` key as per the Core convention.
 */
fun InferenceResult(
    text: String = "",
    finishReason: FinishReason? = null,
    toolCalls: List<ToolCall> = emptyList(),
    usage: TokenUsage? = null,
    metadata: Map<String, String> = emptyMap(),
    thinkingContent: String? = null,
): InferenceResult {
    val effectiveFinishReason = finishReason
        ?: if (toolCalls.isNotEmpty()) FinishReason.TOOL_CALL else FinishReason.STOP
    val effectiveMetadata = when {
        thinkingContent != null -> metadata + ("thinking" to thinkingContent)
        else -> metadata
    }
    val result = InferenceResult(text, effectiveFinishReason, toolCalls, effectiveMetadata)
    result.usage = usage
    return result
}

// ── InferenceResult extension properties ─────────────────────────────────────

/** True when the model requested function invocations instead of producing a text reply. */
val InferenceResult.hasToolCalls: Boolean
    get() = toolCalls.isNotEmpty()

/** True when the result is a final text reply (no tool calls). */
val InferenceResult.isTextResponse: Boolean
    get() = !hasToolCalls

/**
 * Chain-of-thought reasoning content; stored in [InferenceResult.metadata]["thinking"].
 * Returns null when the connector did not produce thinking output.
 */
val InferenceResult.thinkingContent: String?
    get() = metadata["thinking"]

// ── StreamChunk extension properties ─────────────────────────────────────────

/**
 * True when this is the final chunk in a streaming response.
 * A chunk is final when [StreamChunk.finishReason] is populated.
 */
val StreamChunk.isFinal: Boolean
    get() = finishReason != null

// ── TokenUsage helpers ────────────────────────────────────────────────────────

/** Accumulates two [TokenUsage] values by summing all token counts. */
operator fun TokenUsage.plus(other: TokenUsage): TokenUsage =
    TokenUsage(
        promptTokens = this.promptTokens + other.promptTokens,
        completionTokens = this.completionTokens + other.completionTokens,
        totalTokens = this.totalTokens + other.totalTokens,
    )

// ── ChatMessage factory ───────────────────────────────────────────────────────

/**
 * Ergonomic factory for [ChatMessage] with SDK-friendly defaults.
 *
 * @param role The role of the message author (System, User, Assistant, Tool).
 * @param text The plain text content of the message.
 * @param toolResults Optional results for a TOOL-role message.
 * @param metadata Optional metadata map.
 * @param thinkingContent Optional chain-of-thought content (stored in metadata["thinking"]).
 */
fun ChatMessage(
    role: ChatRole,
    text: String = "",
    toolResults: List<ToolResult> = emptyList(),
    metadata: Map<String, String> = emptyMap(),
    thinkingContent: String? = null,
): ChatMessage {
    val parts = if (text.isNotEmpty()) {
        val part = ContentPart(ContentPartType.TEXT, emptyMap())
        part.text = text
        listOf(part)
    } else {
        emptyList()
    }
    val effectiveMetadata = if (thinkingContent != null) {
        metadata + ("thinking" to thinkingContent)
    } else {
        metadata
    }
    return ChatMessage(role, parts, toolResults, effectiveMetadata)
}

// ── ChatMessage helpers ───────────────────────────────────────────────────────

/**
 * Extracts the text content from the first TEXT [ContentPart] in this message.
 *
 * Returns an empty string when no TEXT part exists (e.g. an assistant tool-call message).
 */
val ChatMessage.textContent: String
    get() = parts.firstOrNull { it.type == ContentPartType.TEXT }?.text ?: ""
