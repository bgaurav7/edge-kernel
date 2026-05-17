import CortexKernel
import CortexKernelCore
import Observation

@MainActor
@Observable
final class InfoViewModel {
    private let repository: ChatRepository

    var selectedPluginName: String?
    var selectedFunctionName: String?
    var argumentValues: [String: String] = [:]
    var lastResult: FunctionInvocationResult?
    var lastInvoked: String?
    var pluginError: String?
    var isInvoking = false
    private var refreshToken = 0

    init(repository: ChatRepository) {
        self.repository = repository
    }

    var modelInfo: CortexKernelCore.ModelInfo {
        _ = refreshToken
        return repository.getModelInfo()
    }

    var diagnostics: AgentDiagnostics? {
        _ = refreshToken
        guard repository.executionPreferences.showDiagnostics else { return nil }
        return repository.getLatestDiagnostics()
    }

    var plugins: [PluginSummary] {
        _ = refreshToken
        return repository.getPlugins()
    }

    func refresh() {
        refreshToken += 1
    }

    func selectFunction(pluginName: String, functionName: String) {
        pluginError = nil
        guard let plugin = repository.getPlugins().first(where: { $0.name == pluginName }),
              let fn = plugin.functions.first(where: { $0.name == functionName }) else { return }
        selectedPluginName = pluginName
        selectedFunctionName = functionName
        argumentValues = Dictionary(uniqueKeysWithValues: fn.parameters.map { ($0.name, "") })
        lastResult = nil
        lastInvoked = nil
    }

    func clearSelection() {
        selectedPluginName = nil
        selectedFunctionName = nil
        argumentValues = [:]
        lastResult = nil
        lastInvoked = nil
        pluginError = nil
    }

    func setArgument(_ key: String, value: String) {
        argumentValues[key] = value
    }

    func invoke() async {
        guard let pluginName = selectedPluginName,
              let functionName = selectedFunctionName else { return }
        pluginError = nil
        isInvoking = true
        let result = await repository.invokePluginFunction(
            pluginName: pluginName,
            functionName: functionName,
            arguments: argumentValues
        )
        lastResult = result
        lastInvoked = "\(pluginName).\(functionName)"
        isInvoking = false
        if !result.success {
            pluginError = result.errorMessage
        }
        refresh()
    }
}
