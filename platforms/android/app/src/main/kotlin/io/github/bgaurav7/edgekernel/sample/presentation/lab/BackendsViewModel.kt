package io.github.bgaurav7.edgekernel.sample.presentation.lab

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.agents.AgentInvokeOptions
import io.github.bgaurav7.edgekernel.agents.ChatCompletionAgent
import io.github.bgaurav7.edgekernel.connectors.ChatCompletionConnector
import io.github.bgaurav7.edgekernel.connectors.defaultExecutionSettings
import io.github.bgaurav7.edgekernel.core.ai.AiAccelerator
import io.github.bgaurav7.edgekernel.lab.BackendResult
import io.github.bgaurav7.edgekernel.lab.Device
import io.github.bgaurav7.edgekernel.lab.Prompts
import io.github.bgaurav7.edgekernel.lab.Run
import io.github.bgaurav7.edgekernel.lab.RunHistory
import io.github.bgaurav7.edgekernel.lab.backendsReportJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class BackendsUiState(
    val running: Boolean = false,
    val status: String = "",
    val results: List<BackendResult> = emptyList(),
    val report: String = "",
)

/** The same short generation on CPU, GPU, NPU and AUTO. A backend that cannot run shows as unavailable, not as a failure. */
class BackendsViewModel(
    private val connectorFor: (AiAccelerator) -> ChatCompletionConnector,
    private val context: Context,
    private val history: RunHistory,
) : ViewModel() {
    private val _state = MutableStateFlow(BackendsUiState())
    val state: StateFlow<BackendsUiState> = _state.asStateFlow()
    private var job: Job? = null

    fun stop() { job?.cancel() }

    fun run() {
        if (_state.value.running) return
        _state.update { BackendsUiState(running = true, status = "Starting…") }
        job = viewModelScope.launch {
            try {
                val (results, model) = withContext(Dispatchers.IO) { measure() }
                val now = System.currentTimeMillis()
                val report = backendsReportJson(results, Device.snapshot(context), model, now)
                withContext(Dispatchers.IO) { history.save("backends", now, results.joinToString { "${it.backend} ${if (it.available) "%.1f tok/s".format(it.tokensPerSec) else "n/a"}" }, report) }
                _state.update { it.copy(report = report, status = "Done") }
            } catch (e: CancellationException) {
                _state.update { it.copy(status = "Stopped") }
                throw e
            } finally {
                _state.update { it.copy(running = false) }
            }
        }
    }

    private suspend fun measure(): Pair<List<BackendResult>, String> {
        val results = mutableListOf<BackendResult>()
        var model = ""
        for (backend in listOf(AiAccelerator.CPU, AiAccelerator.GPU, AiAccelerator.NPU, AiAccelerator.AUTO)) {
            _state.update { it.copy(status = "${backend.name}…") }
            val result = try {
                val connector = connectorFor(backend)
                if (model.isEmpty()) model = connector.fetchModelInfo().modelId
                generate(connector, backend.name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                BackendResult(backend.name, available = false, error = e.message ?: e.javaClass.simpleName)
            }
            results += result
            _state.update { it.copy(results = results.toList()) }
        }
        return results to model
    }

    private suspend fun generate(connector: ChatCompletionConnector, name: String): BackendResult {
        val kernel = Kernel.builder().withChatCompletion(connector).build()
        val settings = defaultExecutionSettings().also { it.maxTokens = MAX_TOKENS }
        val start = System.nanoTime()
        val tokenAtMs = ArrayList<Double>()
        ChatCompletionAgent(kernel).invokeStreaming(Prompts.SHORT, AgentInvokeOptions(executionSettings = settings)).collect { chunk ->
            if (chunk.text.isNotEmpty()) tokenAtMs += (System.nanoTime() - start) / 1e6
        }
        val run = Run.fromTokenTimes(tokenAtMs, (System.nanoTime() - start) / 1e6, 0.0, warmup = false)
        return BackendResult(name, true, ttftMs = run.ttftMs, tokensPerSec = run.tokensPerSec, tokens = run.tokens)
    }

    private companion object {
        const val MAX_TOKENS = 32
    }
}
