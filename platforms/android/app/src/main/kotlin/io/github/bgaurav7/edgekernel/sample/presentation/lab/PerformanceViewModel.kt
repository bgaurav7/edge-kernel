package io.github.bgaurav7.edgekernel.sample.presentation.lab

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.agents.AgentInvokeOptions
import io.github.bgaurav7.edgekernel.agents.ChatCompletionAgent
import io.github.bgaurav7.edgekernel.connectors.ChatCompletionConnector
import io.github.bgaurav7.edgekernel.connectors.defaultExecutionSettings
import io.github.bgaurav7.edgekernel.lab.Device
import io.github.bgaurav7.edgekernel.lab.PerformanceReport
import io.github.bgaurav7.edgekernel.lab.Prompts
import io.github.bgaurav7.edgekernel.lab.Run
import io.github.bgaurav7.edgekernel.lab.RunHistory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PerformanceUiState(
    val iterations: Int = 5,
    val warmups: Int = 1,
    val longPrompt: Boolean = false,
    val running: Boolean = false,
    val status: String = "",
    val runs: List<Run> = emptyList(),
    val report: PerformanceReport? = null,
    val error: String = "",
)

/** Warm up, then time N streamed generations: first token, total, tokens per second, memory. */
class PerformanceViewModel(
    private val connector: ChatCompletionConnector,
    private val context: Context,
    private val history: RunHistory,
) : ViewModel() {
    private val kernel by lazy { Kernel.builder().withChatCompletion(connector).build() }
    private val _state = MutableStateFlow(PerformanceUiState())
    val state: StateFlow<PerformanceUiState> = _state.asStateFlow()
    private var job: Job? = null

    fun setIterations(n: Int) = _state.update { it.copy(iterations = n) }
    fun setWarmups(n: Int) = _state.update { it.copy(warmups = n) }
    fun setLongPrompt(long: Boolean) = _state.update { it.copy(longPrompt = long) }

    fun stop() {
        job?.cancel()
    }

    fun run() {
        val s = _state.value
        if (s.running) return
        _state.update { it.copy(running = true, runs = emptyList(), report = null, error = "", status = "Loading model…") }
        job = viewModelScope.launch {
            try {
                val report = withContext(Dispatchers.IO) { measure(s).also { saveRun(it) } }
                _state.update { it.copy(report = report, runs = report.runs, status = "Done") }
            } catch (e: CancellationException) {
                _state.update { it.copy(status = "Stopped") }
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = "Error: ${e.message}", status = "") }
            } finally {
                _state.update { it.copy(running = false) }
            }
        }
    }

    private fun saveRun(r: PerformanceReport) {
        val sum = r.summary
        history.save("performance", r.timestamp, "%.1f tok/s, TTFT %.0f ms".format(sum.tokensPerSecMedian, sum.ttft.median), r.toJson())
    }

    private suspend fun measure(s: PerformanceUiState): PerformanceReport {
        val prompt = if (s.longPrompt) Prompts.LONG else Prompts.SHORT
        val device = Device.snapshot(context)
        val runs = mutableListOf<Run>()
        for (i in 1..s.warmups + s.iterations) {
            val warmup = i <= s.warmups
            _state.update { it.copy(status = if (warmup) "Warm-up $i/${s.warmups}…" else "Run ${i - s.warmups}/${s.iterations}…") }
            runs += generate(prompt, warmup)
            _state.update { it.copy(runs = runs.toList()) }
        }
        return PerformanceReport(
            device = device + ("thermal_end" to Device.thermal(context)),
            model = connector.fetchModelInfo().modelId,
            // shortcut: the sample connector is built with the AUTO accelerator; the backend that ran is not read back.
            backend = "AUTO",
            prompt = if (s.longPrompt) "long" else "short",
            iterations = s.iterations,
            warmups = s.warmups,
            maxTokens = MAX_TOKENS,
            runs = runs,
            timestamp = System.currentTimeMillis(),
        )
    }

    private suspend fun generate(prompt: String, warmup: Boolean): Run {
        val settings = defaultExecutionSettings().also { it.maxTokens = MAX_TOKENS }
        val agent = ChatCompletionAgent(kernel)
        val memBefore = Device.memoryMb()
        val start = System.nanoTime()
        val tokenAtMs = ArrayList<Double>()
        // Each non-empty chunk counts as one token, as the old bench did.
        agent.invokeStreaming(prompt, AgentInvokeOptions(executionSettings = settings)).collect { chunk ->
            if (chunk.text.isNotEmpty()) tokenAtMs += (System.nanoTime() - start) / 1e6
        }
        val totalMs = (System.nanoTime() - start) / 1e6
        return Run.fromTokenTimes(tokenAtMs, totalMs, Device.memoryMb() - memBefore, warmup)
    }

    private companion object {
        const val MAX_TOKENS = 128
    }
}
