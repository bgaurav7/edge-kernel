package com.cortexswarm.cortexkernel.diagnostics

import com.cortexswarm.cortexkernel.planning.ToolCallRecord

/**
 * Runtime diagnostics attached to every [com.cortexswarm.cortexkernel.agents.AgentResponse].
 *
 * All fields are optional — connectors that do not report a given signal leave the
 * corresponding field null or empty, ensuring backward compatibility.
 *
 * Example:
 * ```kotlin
 * val response = agent.invoke("What's the weather in Mumbai?")
 * println(response.diagnostics?.usage)
 * println(response.diagnostics?.toolCalls)
 * println(response.diagnostics?.thinking)
 * println(response.diagnostics?.timings)
 * println(response.diagnostics?.modelInfo)
 * ```
 *
 * @param usage      Aggregated token counts across all tool-call iterations.
 * @param toolCalls  Ordered record of every function invoked during the loop.
 * @param thinking   Reasoning / chain-of-thought text produced before the final answer.
 * @param timings    Wall-clock measurements for the invocation.
 * @param modelInfo  Connector and model descriptor.
 */
data class AgentDiagnostics(
    val usage: TokenUsage? = null,
    val toolCalls: List<ToolCallRecord> = emptyList(),
    val thinking: String? = null,
    val timings: ExecutionTimings? = null,
    val modelInfo: ModelMetadata? = null,
)
