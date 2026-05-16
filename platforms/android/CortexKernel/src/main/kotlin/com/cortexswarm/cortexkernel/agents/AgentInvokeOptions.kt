package com.cortexswarm.cortexkernel.agents

import com.cortexswarm.cortexkernel.connectors.ExecutionSettings

/**
 * Per-invocation options forwarded to the underlying connector.
 *
 * @param executionSettings Inference parameters (temperature, max tokens, etc.).
 */
data class AgentInvokeOptions(
    val executionSettings: ExecutionSettings = ExecutionSettings(),
)
