package com.cortexswarm.cortexkernel.agents

import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.planning.AutoFunctionCalling

/**
 * Per-invocation options forwarded to the underlying connector and tool-call loop.
 *
 * @param executionSettings  Inference parameters (temperature, max tokens, etc.).
 * @param maxToolIterations  Maximum connector round-trips allowed per [ChatCompletionAgent.invoke]
 *                           call when plugins are registered. Maps directly to
 *                           [AutoFunctionCalling.maxIterations].
 */
data class AgentInvokeOptions(
    val executionSettings: ExecutionSettings = ExecutionSettings(),
    val maxToolIterations: Int = AutoFunctionCalling.DEFAULT_MAX_ITERATIONS,
)
