import Observation

@MainActor
@Observable
final class InfoViewModel {
    private let fetchModelInfo: FetchModelInfoUseCase
    private let getPlugins: GetPluginsUseCase
    private let setPluginEnabledUseCase: SetPluginEnabledUseCase
    private let invokePluginFunction: InvokePluginFunctionUseCase

    var selectedPluginName: String?
    var selectedFunctionName: String?
    var argumentValues: [String: String] = [:]
    var lastResult: FunctionInvocationResult?
    var lastInvoked: String?
    var pluginError: String?
    var isInvoking = false
    private var pluginsRefreshToken = 0

    init(
        fetchModelInfo: FetchModelInfoUseCase,
        getPlugins: GetPluginsUseCase,
        setPluginEnabledUseCase: SetPluginEnabledUseCase,
        invokePluginFunction: InvokePluginFunctionUseCase
    ) {
        self.fetchModelInfo = fetchModelInfo
        self.getPlugins = getPlugins
        self.setPluginEnabledUseCase = setPluginEnabledUseCase
        self.invokePluginFunction = invokePluginFunction
    }

    var connectorName: String { fetchModelInfo().connectorName }
    var modelId: String { fetchModelInfo().modelId }
    var turnCount: Int { fetchModelInfo().turnCount }

    var plugins: [PluginSummary] {
        _ = pluginsRefreshToken
        return getPlugins()
    }

    func setPluginEnabled(pluginName: String, enabled: Bool) {
        setPluginEnabledUseCase(pluginName: pluginName, enabled: enabled)
        pluginsRefreshToken += 1
    }

    func selectFunction(pluginName: String, functionName: String) {
        pluginError = nil
        guard let plugin = getPlugins().first(where: { $0.name == pluginName }),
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
        let result = await invokePluginFunction(
            FunctionInvocationRequest(
                pluginName: pluginName,
                functionName: functionName,
                arguments: argumentValues
            )
        )
        lastResult = result
        lastInvoked = "\(pluginName).\(functionName)"
        isInvoking = false
        if !result.success {
            pluginError = result.errorMessage
        }
    }
}
