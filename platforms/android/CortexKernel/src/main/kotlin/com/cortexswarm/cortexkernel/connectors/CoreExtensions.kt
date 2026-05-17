package com.cortexswarm.cortexkernel.connectors

import com.cortexswarm.com.cortexswarm.cortexkernel.core.FinishReason
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolCall
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolCallChunk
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

/** Metadata keys for reconstructing [TokenUsage] from a final [StreamChunk]. */
object StreamingMetadataKeys {
    const val USAGE_PROMPT = "usage.prompt_tokens"
    const val USAGE_COMPLETION = "usage.completion_tokens"
    const val USAGE_TOTAL = "usage.total_tokens"
}

fun TokenUsage.toStreamingMetadata(): Map<String, String> = mapOf(
    StreamingMetadataKeys.USAGE_PROMPT to promptTokens.toString(),
    StreamingMetadataKeys.USAGE_COMPLETION to completionTokens.toString(),
    StreamingMetadataKeys.USAGE_TOTAL to totalTokens.toString(),
)

fun Map<String, String>.usageFromStreamingMetadata(): TokenUsage? {
    val prompt = this[StreamingMetadataKeys.USAGE_PROMPT]?.toIntOrNull() ?: return null
    val completion = this[StreamingMetadataKeys.USAGE_COMPLETION]?.toIntOrNull() ?: return null
    val total = this[StreamingMetadataKeys.USAGE_TOTAL]?.toIntOrNull() ?: return null
    return TokenUsage(prompt, completion, total)
}

fun assembleInferenceResult(
    text: String,
    toolCalls: List<ToolCall>,
    finishReason: FinishReason,
    metadata: Map<String, String> = emptyMap(),
    usage: TokenUsage? = metadata.usageFromStreamingMetadata(),
): InferenceResult = makeInferenceResult(
    text = text,
    finishReason = finishReason,
    toolCalls = toolCalls,
    usage = usage,
    metadata = metadata.filterKeys { !it.startsWith("usage.") },
)

internal fun toolCallArgumentsJson(arguments: Map<String, String>): String {
    if (arguments.isEmpty()) return "{}"
    return arguments.entries.joinToString(",", prefix = "{", postfix = "}") {
        "\"${it.key}\":\"${it.value}\""
    }
}

/** Emits [StreamChunk]s from a blocking [InferenceResult] including tool-call fragments. */
fun inferenceResultToStreamChunks(result: InferenceResult): List<StreamChunk> {
    val chunks = mutableListOf<StreamChunk>()
    var index = 0
    if (result.text.isNotEmpty()) {
        chunks.add(StreamChunk(result.text, index++, result.metadata))
    }
    result.toolCalls.forEachIndexed { i, call ->
        val chunk = StreamChunk("", index++, emptyMap())
        val tcc = ToolCallChunk(i, toolCallArgumentsJson(call.arguments))
        tcc.id = call.id
        tcc.name = call.name
        chunk.toolCallChunk = tcc
        chunks.add(chunk)
    }
    val finalMeta = result.metadata + (result.usage?.toStreamingMetadata() ?: emptyMap())
    val final = StreamChunk("", index, finalMeta)
    final.finishReason = result.finishReason
    chunks.add(final)
    return chunks
}
