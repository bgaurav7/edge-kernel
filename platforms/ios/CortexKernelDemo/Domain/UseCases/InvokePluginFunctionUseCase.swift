import Foundation

struct InvokePluginFunctionUseCase {
    private let repository: ChatRepository

    init(repository: ChatRepository) {
        self.repository = repository
    }

    func callAsFunction(_ request: FunctionInvocationRequest) async -> FunctionInvocationResult {
        await repository.invokePluginFunction(
            pluginName: request.pluginName,
            functionName: request.functionName,
            arguments: request.arguments
        )
    }
}
