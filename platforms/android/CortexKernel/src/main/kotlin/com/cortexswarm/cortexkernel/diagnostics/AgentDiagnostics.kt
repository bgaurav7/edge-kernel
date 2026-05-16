package com.cortexswarm.cortexkernel.diagnostics

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ModelInfo
import com.cortexswarm.com.cortexswarm.cortexkernel.core.TokenUsage
import com.cortexswarm.cortexkernel.planning.ToolCallRecord

/**
 * Runtime diagnostics attached to every [com.cortexswarm.cortexkernel.agents.AgentResponse].
 *
 * Uses canonical [TokenUsage] and [ModelInfo] from `CortexKernelCore` as the shared data layer.
 * All fields are optional — connectors that do not report a given signal leave the
 * corresponding field null or empty, ensuring backward compatibility.
 *
 * Example:
 * ```kotlin
 * val response = agent.invoke("What's the weather in Mumbai?")
 * response.diagnostics?.usage?.let { println("Tokens: ${it.totalTokens}") }
 * response.diagnostics?.modelInfo?.let { println("Model: ${it.modelId}") }
 * response.diagnostics?.thinking?.let { println("Thinking: $it") }
 * ```
 *
 * @param usage      Aggregated token counts across all tool-call iterations.
 * @param toolCalls  Ordered record of every function invoked during the loop.
 * @param thinking   Reasoning / chain-of-thought text produced before the final answer.
 * @param timings    Wall-clock measurements for the invocation.
 * @param modelInfo  Core model identity and capability descriptor.
 */
data class AgentDiagnostics(
    val usage: TokenUsage? = null,
    val toolCalls: List<ToolCallRecord> = emptyList(),
    val thinking: String? = null,
    val timings: ExecutionTimings? = null,
    val modelInfo: ModelInfo? = null,
)
