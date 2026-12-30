package io.github.bgaurav7.edgekernel.planning

import io.github.bgaurav7.edgekernel.connectors.ToolCall
import io.github.bgaurav7.edgekernel.plugins.FunctionFilter
import io.github.bgaurav7.edgekernel.plugins.FunctionResult
import io.github.bgaurav7.edgekernel.plugins.PluginRegistry
import kotlin.coroutines.cancellation.CancellationException

/** Splits `Plugin.function` into its two parts; a name with no dot is both. */
internal fun parseToolName(name: String): Pair<String, String> {
    val dot = name.indexOf('.')
    return if (dot > 0) name.substring(0, dot) to name.substring(dot + 1) else name to name
}

/**
 * Runs one tool call through [filters] (first is outermost), then the registered function.
 * Fails closed: a filter that throws gives an error result and the function does not run
 * unless that filter already called `next`.
 */
internal fun invokeToolWithFilters(
    call: ToolCall,
    plugins: PluginRegistry,
    filters: List<FunctionFilter>,
): FunctionResult {
    fun runFunction(target: ToolCall): FunctionResult = try {
        val (pluginName, functionName) = parseToolName(target.name)
        plugins.getPlugin(pluginName)?.functions?.get(functionName)?.invoke(target.arguments)
            ?: FunctionResult.Error(
                "Plugin or function not found: '${target.name}'. " +
                    "Ensure the plugin is registered with KernelBuilder.withPlugin()."
            )
    } catch (e: Exception) {
        FunctionResult.Error(e.message ?: "Unknown error")
    }

    var next: (ToolCall) -> FunctionResult = ::runFunction
    for (filter in filters.reversed()) {
        val inner = next
        next = { target -> filter.invoke(target, inner) }
    }
    return try {
        // A copy: ToolCall is mutable, and history must keep what the model asked for.
        next(ToolCall(call.id, call.name, call.arguments.toMap()))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        FunctionResult.Error(e.message ?: "Unknown error")
    }
}

/** Tool results are capped before they are recorded: huge outputs would bloat history and the next prompt. */
internal const val MAX_TOOL_RESULT_CHARS = 16_000
internal const val TOOL_RESULT_TRUNCATED_SUFFIX = " [truncated]"

/** Caps a tool result at [MAX_TOOL_RESULT_CHARS] characters, marking capped results. */
internal fun truncateToolResult(result: String): String =
    if (result.length > MAX_TOOL_RESULT_CHARS) result.take(MAX_TOOL_RESULT_CHARS) + TOOL_RESULT_TRUNCATED_SUFFIX else result
