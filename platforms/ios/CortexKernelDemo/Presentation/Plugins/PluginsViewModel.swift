import CortexKernel
import Observation

@MainActor
@Observable
final class PluginsViewModel {
    private let kernel: CortexKernel

    var plugins: [Plugin] = []
    var selectedPluginName: String? = nil
    var selectedFunctionName: String? = nil
    var argumentValues: [String: String] = [:]
    var lastResult: FunctionResult? = nil
    var lastInvoked: String? = nil

    init(kernel: CortexKernel) {
        self.kernel = kernel
        plugins = kernel.plugins.allPlugins
    }

    var selectedFunction: KernelFunctionDefinition? {
        guard let pName = selectedPluginName, let fName = selectedFunctionName else { return nil }
        return kernel.plugins.getFunction(pluginName: pName, functionName: fName)
    }

    func selectFunction(pluginName: String, functionName: String) {
        selectedPluginName = pluginName
        selectedFunctionName = functionName
        let params = kernel.plugins.getFunction(pluginName: pluginName, functionName: functionName)?
            .metadata.parameters ?? []
        argumentValues = params.reduce(into: [:]) { $0[$1.name] = "" }
        lastResult = nil
        lastInvoked = nil
    }

    func setArgument(_ key: String, value: String) {
        argumentValues[key] = value
    }

    func clearSelection() {
        selectedPluginName = nil
        selectedFunctionName = nil
        argumentValues = [:]
        lastResult = nil
        lastInvoked = nil
    }

    func invoke() {
        guard let pluginName = selectedPluginName,
              let functionName = selectedFunctionName else { return }
        do {
            lastResult = try kernel.invokeFunction(pluginName, functionName, arguments: argumentValues)
        } catch let e as PluginNotFoundError {
            lastResult = .failure(e.localizedDescription)
        } catch let e as FunctionNotFoundError {
            lastResult = .failure(e.localizedDescription)
        } catch let e as FunctionInvocationError {
            lastResult = .failure(e.message)
        } catch {
            lastResult = .failure(error.localizedDescription)
        }
        lastInvoked = "\(pluginName).\(functionName)"
    }
}
