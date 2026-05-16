package com.cortexswarm.cortexkernel.demo.presentation.plugins

import androidx.lifecycle.ViewModel
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.plugins.FunctionResult
import com.cortexswarm.cortexkernel.plugins.FunctionInvocationException
import com.cortexswarm.cortexkernel.plugins.FunctionNotFoundException
import com.cortexswarm.cortexkernel.plugins.PluginNotFoundException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class PluginsViewModel(
    private val kernel: CortexKernel,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        PluginsUiState(plugins = kernel.plugins.allPlugins),
    )
    val uiState: StateFlow<PluginsUiState> = _uiState.asStateFlow()

    fun selectFunction(pluginName: String, functionName: String) {
        val params = kernel.plugins
            .getPlugin(pluginName)
            ?.functions?.get(functionName)
            ?.metadata?.parameters
            ?: emptyList()
        _uiState.update {
            it.copy(
                selectedPluginName = pluginName,
                selectedFunctionName = functionName,
                argumentValues = params.associate { p -> p.name to "" },
                lastResult = null,
                lastInvoked = null,
            )
        }
    }

    fun setArgument(key: String, value: String) {
        _uiState.update { it.copy(argumentValues = it.argumentValues + (key to value)) }
    }

    fun clearSelection() {
        _uiState.update {
            it.copy(
                selectedPluginName = null,
                selectedFunctionName = null,
                argumentValues = emptyMap(),
                lastResult = null,
                lastInvoked = null,
            )
        }
    }

    fun invoke() {
        val pluginName = _uiState.value.selectedPluginName ?: return
        val functionName = _uiState.value.selectedFunctionName ?: return
        val args = _uiState.value.argumentValues

        val result = try {
            kernel.invokeFunction(pluginName, functionName, args)
        } catch (e: PluginNotFoundException) {
            FunctionResult.Error(e.message ?: "Plugin not found")
        } catch (e: FunctionNotFoundException) {
            FunctionResult.Error(e.message ?: "Function not found")
        } catch (e: FunctionInvocationException) {
            FunctionResult.Error(e.message ?: "Invocation failed")
        }

        _uiState.update {
            it.copy(
                lastResult = result,
                lastInvoked = "$pluginName.$functionName",
            )
        }
    }
}
