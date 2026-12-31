import Foundation
import EdgeKernelCoreKit

/// Splits `Plugin.function` into its two parts; a name with no dot is both.
func parseToolName(_ name: String) -> (plugin: String, function: String) {
    let components = name.split(separator: ".", maxSplits: 1)
    if components.count == 2 {
        return (String(components[0]), String(components[1]))
    }
    return (name, name)
}

/// Runs one tool call through `filters` (first is outermost), then the registered function.
/// Fails closed: a filter that throws gives a failure result and the function does not run
/// unless that filter already called `next`.
func invokeToolWithFilters(_ call: ToolCall, plugins: PluginRegistry, filters: [FunctionFilter]) throws -> FunctionResult {
    func runFunction(_ target: ToolCall) throws -> FunctionResult {
        do {
            let (pluginName, functionName) = parseToolName(target.name)
            if let plugin = plugins.getPlugin(named: pluginName),
               let function = plugin.functions[functionName] {
                return try function.invoke(arguments: target.arguments)
            } else {
                return .failure(
                    "Plugin or function not found: '\(target.name)'. " +
                        "Ensure the plugin is registered via KernelBuilder.withPlugin()."
                )
            }
        } catch {
            return .failure(error.localizedDescription)
        }
    }

    var next: (ToolCall) throws -> FunctionResult = runFunction
    for filter in filters.reversed() {
        let inner = next
        next = { target throws in try filter(target, inner) }
    }
    do {
        return try next(call)
    } catch let cancellation as CancellationError {
        throw cancellation
    } catch {
        return .failure(error.localizedDescription)
    }
}

/// Tool results are capped before they are recorded: huge outputs would bloat history and the next prompt.
let maxToolResultChars = 16_000

/// Caps a tool result at `maxToolResultChars` characters, marking capped results.
func truncateToolResult(_ result: String) -> String {
    guard result.count > maxToolResultChars else { return result }
    return String(result.prefix(maxToolResultChars)) + " [truncated]"
}
