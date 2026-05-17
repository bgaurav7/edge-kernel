package com.cortexswarm.cortexkernel.agents

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ExecutionSettings
import com.cortexswarm.cortexkernel.connectors.autoToolChoice
import com.cortexswarm.cortexkernel.connectors.noToolChoice
import com.cortexswarm.cortexkernel.connectors.specificToolChoice
import com.cortexswarm.cortexkernel.planning.AutoFunctionCalling

/**
 * Per-invocation options forwarded to the underlying connector and tool-call loop.
 *
 * @param executionSettings  Inference parameters (temperature, max tokens, etc.).
 *                           Defaults to conservative settings suitable for most use cases.
 * @param maxToolIterations  Maximum connector round-trips allowed per [ChatCompletionAgent.invoke]
 *                           call when plugins are registered. Maps directly to
 *                           [AutoFunctionCalling.maxIterations].
 */
data class AgentInvokeOptions(
    val executionSettings: ExecutionSettings = defaultExecutionSettings(),
    val maxToolIterations: Int = AutoFunctionCalling.DEFAULT_MAX_ITERATIONS,
) {
    /** Sets [ExecutionSettings.toolChoice] to AUTO. */
    fun withAutoToolChoice(): AgentInvokeOptions =
        copy(executionSettings = executionSettings.apply { toolChoice = autoToolChoice() })

    /** Sets [ExecutionSettings.toolChoice] to NONE (disables tool calling). */
    fun withNoToolChoice(): AgentInvokeOptions =
        copy(executionSettings = executionSettings.apply { toolChoice = noToolChoice() })

    /** Sets [ExecutionSettings.toolChoice] to REQUIRED for a specific tool. */
    fun withSpecificTool(name: String): AgentInvokeOptions =
        copy(executionSettings = executionSettings.apply { toolChoice = specificToolChoice(name) })
}

/**
 * Default [ExecutionSettings] for agent invocations.
 *
 * Uses conservative defaults: temperature 0.0 (deterministic), backend-default max tokens,
 * nucleus sampling disabled, no tools injected (AutoFunctionCalling injects tools at call time).
 */
fun defaultExecutionSettings(): ExecutionSettings =
    ExecutionSettings(0.0f, 0, 1.0f, emptyList(), 1, emptyList())
