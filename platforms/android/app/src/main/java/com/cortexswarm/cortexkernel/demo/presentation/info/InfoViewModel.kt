package com.cortexswarm.cortexkernel.demo.presentation.info

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.domain.models.FunctionInvocationRequest
import com.cortexswarm.cortexkernel.demo.domain.usecases.FetchModelInfoUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.GetDiagnosticsUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.GetPluginsUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.InvokePluginFunctionUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.SetPluginEnabledUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class InfoViewModel(
    private val fetchModelInfo: FetchModelInfoUseCase,
    private val getDiagnostics: GetDiagnosticsUseCase,
    private val getPlugins: GetPluginsUseCase,
    private val setPluginEnabledUseCase: SetPluginEnabledUseCase,
    private val invokePluginFunction: InvokePluginFunctionUseCase,
    private val repository: ChatRepository,
) : ViewModel() {

    private val selection = MutableStateFlow(SelectionState())
    private val invocation = MutableStateFlow(InvocationState())
    private val pluginError = MutableStateFlow<String?>(null)
    private val refreshTick = MutableStateFlow(0)

    private val panelState = combine(selection, invocation, pluginError, refreshTick) { sel, inv, error, _ ->
        PanelState(sel, inv, error)
    }

    val uiState: StateFlow<InfoUiState> = combine(
        panelState,
        repository.latestDiagnostics,
        repository.executionPreferences,
    ) { panel, diagnostics, prefs ->
        val sel = panel.selection
        val inv = panel.invocation
        val error = panel.pluginError
        val info = fetchModelInfo()
        val diag = if (prefs.showDiagnostics) diagnostics else null
        InfoUiState(
            modelInfo = info.toUiModel(),
            usage = diag?.toUsageUiModel(),
            timing = diag?.toTimingUiModel(),
            thinkingContent = diag?.thinkingContent,
            toolCalls = diag?.toolCallsUi() ?: emptyList(),
            showDiagnostics = prefs.showDiagnostics,
            plugins = getPlugins(),
            selectedPluginName = sel.pluginName,
            selectedFunctionName = sel.functionName,
            argumentValues = sel.argumentValues,
            lastResult = inv.lastResult,
            lastInvoked = inv.lastInvoked,
            pluginError = error,
            isInvoking = inv.isInvoking,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = InfoUiState(),
    )

    fun refresh() {
        refreshTick.update { it + 1 }
    }

    fun setPluginEnabled(pluginName: String, enabled: Boolean) {
        setPluginEnabledUseCase(pluginName, enabled)
        refresh()
    }

    fun selectFunction(pluginName: String, functionName: String) {
        pluginError.value = null
        val plugin = getPlugins().find { it.name == pluginName } ?: return
        val fn = plugin.functions.find { it.name == functionName } ?: return
        selection.value = SelectionState(
            pluginName = pluginName,
            functionName = functionName,
            argumentValues = fn.parameters.associate { it.name to "" },
        )
        invocation.value = InvocationState()
    }

    fun clearSelection() {
        selection.value = SelectionState()
        invocation.value = InvocationState()
        pluginError.value = null
    }

    fun setArgument(key: String, value: String) {
        selection.update { it.copy(argumentValues = it.argumentValues + (key to value)) }
    }

    fun invoke() {
        val sel = selection.value
        val pluginName = sel.pluginName ?: return
        val functionName = sel.functionName ?: return
        pluginError.value = null
        invocation.update { it.copy(isInvoking = true) }
        viewModelScope.launch {
            val result = invokePluginFunction(
                FunctionInvocationRequest(
                    pluginName = pluginName,
                    functionName = functionName,
                    arguments = sel.argumentValues,
                ),
            )
            invocation.value = InvocationState(
                lastResult = result,
                lastInvoked = "$pluginName.$functionName",
                isInvoking = false,
            )
            if (!result.success) {
                pluginError.value = result.errorMessage
            }
        }
    }

    private data class SelectionState(
        val pluginName: String? = null,
        val functionName: String? = null,
        val argumentValues: Map<String, String> = emptyMap(),
    )

    private data class InvocationState(
        val lastResult: com.cortexswarm.cortexkernel.demo.domain.models.FunctionInvocationResult? = null,
        val lastInvoked: String? = null,
        val isInvoking: Boolean = false,
    )

    private data class PanelState(
        val selection: SelectionState,
        val invocation: InvocationState,
        val pluginError: String?,
    )
}
