package com.cortexswarm.cortexkernel.demo.domain.usecases

import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.domain.models.FunctionInvocationRequest
import com.cortexswarm.cortexkernel.demo.domain.models.FunctionInvocationResult

class InvokePluginFunctionUseCase(
    private val repository: ChatRepository,
) {
    suspend operator fun invoke(request: FunctionInvocationRequest): FunctionInvocationResult =
        repository.invokePluginFunction(
            pluginName = request.pluginName,
            functionName = request.functionName,
            arguments = request.arguments,
        )
}
