package io.github.bgaurav7.edgekernel.sample.presentation.info

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bgaurav7.edgekernel.sample.data.repository.ChatRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class InfoViewModel(
    private val repository: ChatRepository,
) : ViewModel() {

    private val selection = MutableStateFlow(SelectionState())
    private val invocation = MutableStateFlow(InvocationState())
    private val pluginError = MutableStateFlow<String?>(null)
    private val refreshTick = MutableStateFlow(0)
    private val embeddingSampleText = MutableStateFlow("EdgeKernel semantic search")
    private val embeddingPreview = MutableStateFlow<String?>(null)
    private val isGeneratingEmbedding = MutableStateFlow(false)
    private val embeddingError = MutableStateFlow<String?>(null)

    private val panelState = combine(selection, invocation, pluginError, refreshTick) { sel, inv, error, _ ->
        PanelState(sel, inv, error)
    }

    val uiState: StateFlow<InfoUiState> = combine(
        combine(panelState, repository.latestDiagnostics, repository.executionPreferences) { panel, diagnostics, prefs ->
            Triple(panel, diagnostics, prefs)
        },
        embeddingSampleText,
        embeddingPreview,
        isGeneratingEmbedding,
        embeddingError,
    ) { triple, sample, preview, generating, embError ->
        val (panel, diagnostics, prefs) = triple
        val sel = panel.selection
        val inv = panel.invocation
        val error = panel.pluginError
        val info = repository.getModelInfo()
        val diag = if (prefs.showDiagnostics) diagnostics else null
        InfoUiState(
            modelInfo = info.toUiModel(),
            usage = diag?.toUsageUi(),
            timing = diag?.toTimingUi(),
            thinkingContent = diag?.thinking,
            toolCalls = diag?.toolCallsUi() ?: emptyList(),
            showDiagnostics = prefs.showDiagnostics,
            plugins = repository.getPlugins(),
            selectedPluginName = sel.pluginName,
            selectedFunctionName = sel.functionName,
            argumentValues = sel.argumentValues,
            lastResult = inv.lastResult,
            lastInvoked = inv.lastInvoked,
            pluginError = error,
            isInvoking = inv.isInvoking,
            embeddingSampleText = sample,
            embeddingPreview = preview,
            isGeneratingEmbedding = generating,
            embeddingError = embError,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = InfoUiState(),
    )

    fun refresh() {
        refreshTick.update { it + 1 }
    }

    fun selectFunction(pluginName: String, functionName: String) {
        pluginError.value = null
        val plugin = repository.getPlugins().find { it.name == pluginName } ?: return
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

    fun setEmbeddingSampleText(text: String) {
        embeddingSampleText.value = text
    }

    fun generateEmbedding() {
        embeddingError.value = null
        isGeneratingEmbedding.value = true
        viewModelScope.launch {
            try {
                val vector = repository.generateEmbedding(embeddingSampleText.value)
                val preview = buildString {
                    append("dim=${vector.size}\n")
                    append(vector.take(8).joinToString(prefix = "[", postfix = "]") { "%.3f".format(it) })
                    if (vector.size > 8) append(" …")
                }
                embeddingPreview.value = preview
            } catch (e: Exception) {
                embeddingError.value = e.message ?: "Embedding failed"
                embeddingPreview.value = null
            } finally {
                isGeneratingEmbedding.value = false
            }
        }
    }

    fun invoke() {
        val sel = selection.value
        val pluginName = sel.pluginName ?: return
        val functionName = sel.functionName ?: return
        pluginError.value = null
        invocation.update { it.copy(isInvoking = true) }
        viewModelScope.launch {
            val result = repository.invokePluginFunction(
                pluginName = pluginName,
                functionName = functionName,
                arguments = sel.argumentValues,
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
        val lastResult: io.github.bgaurav7.edgekernel.sample.domain.FunctionInvocationResult? = null,
        val lastInvoked: String? = null,
        val isInvoking: Boolean = false,
    )

    private data class PanelState(
        val selection: SelectionState,
        val invocation: InvocationState,
        val pluginError: String?,
    )
}
