package io.github.bgaurav7.litekernel.agents

import io.github.bgaurav7.litekernel.connectors.ExecutionSettings
import io.github.bgaurav7.litekernel.connectors.autoToolChoice
import io.github.bgaurav7.litekernel.connectors.defaultExecutionSettings
import io.github.bgaurav7.litekernel.connectors.noToolChoice
import io.github.bgaurav7.litekernel.connectors.specificToolChoice
import io.github.bgaurav7.litekernel.planning.AutoFunctionCalling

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
