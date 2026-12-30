package io.github.bgaurav7.edgekernel.sample.presentation.lab

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.connectors.ChatCompletionConnector
import io.github.bgaurav7.edgekernel.lab.Device
import io.github.bgaurav7.edgekernel.lab.EdgeEval
import io.github.bgaurav7.edgekernel.lab.EvalOutcome
import io.github.bgaurav7.edgekernel.lab.EvalResult
import io.github.bgaurav7.edgekernel.lab.RunHistory
import io.github.bgaurav7.edgekernel.lab.toReportJson
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class EdgeEvalUiState(
    val limit: Int = 10,
    val available: Int = 0,
    val running: Boolean = false,
    val status: String = "",
    val result: EvalResult? = null,
    val report: String = "",
    val error: String = "",
)

/** EdgeMMEval text, image and audio rows run one at a time. The dataset is staged by hand under [dir]. */
class EdgeEvalViewModel(
    private val connector: () -> ChatCompletionConnector,
    private val context: Context,
    private val dir: File,
    private val history: RunHistory,
) : ViewModel() {
    private val kernel by lazy { Kernel.builder().withChatCompletion(connector()).build() }
    private val metadata = File(dir, "metadata.jsonl")
    private val _state = MutableStateFlow(EdgeEvalUiState(error = if (metadata.exists()) "" else missingMessage()))
    val state: StateFlow<EdgeEvalUiState> = _state.asStateFlow()
    private var job: Job? = null

    private fun missingMessage() = "EdgeMMEval is not on this device. Copy edge-mmeval/data/test/ (metadata.jsonl, images/, audio/) to ${dir.absolutePath}"

    fun setLimit(n: Int) = _state.update { it.copy(limit = n) }
    fun stop() { job?.cancel() }

    fun run() {
        if (_state.value.running) return
        if (!metadata.exists()) {
            _state.update { it.copy(error = missingMessage()) }
            return
        }
        val limit = _state.value.limit
        _state.update { it.copy(running = true, result = null, report = "", error = "", status = "Loading model…") }
        job = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { measure(limit) }
                val now = System.currentTimeMillis()
                val report = result.toReportJson(Device.snapshot(context), connector().fetchModelInfo().modelId, "AUTO", now)
                withContext(Dispatchers.IO) { history.save("edgemmeval", now, "${result.passed}/${result.outcomes.size} passed", report) }
                _state.update { it.copy(result = result, report = report, status = "Done") }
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

    private suspend fun measure(limit: Int): EvalResult {
        val all = EdgeEval.parse(metadata.readText())
        // Spread the limit over the modalities so a short run still touches text, image and audio.
        val byModality = all.groupBy { it.modality }.values
        val picked = (0 until limit).flatMap { i -> byModality.mapNotNull { it.getOrNull(i) } }.take(limit)
        _state.update { it.copy(available = all.size) }
        val outcomes = mutableListOf<EvalOutcome>()
        val start = System.nanoTime()
        for ((i, s) in picked.withIndex()) {
            _state.update { it.copy(status = "${s.testId} (${i + 1}/${picked.size})…") }
            val output = runCatching {
                askOnce(kernel, s.prompt, MAX_TOKENS) { agent ->
                    val name = s.file ?: return@askOnce
                    val file = EdgeEval.resolveFile(dir, name)
                        ?: throw IOException("unsafe or oversized file: $name")
                    when {
                        s.modality == "image" -> agent.history.addUserImage(file.readBytes(), if (file.extension == "png") "image/png" else "image/jpeg")
                        s.modality == "audio" -> agent.history.addUserAudio(file.readBytes())
                    }
                }
            }.getOrElse { "__ERROR ${it.message}" }
            outcomes += EvalOutcome(s, output, EdgeEval.score(s, output))
            _state.update { it.copy(result = EvalResult(outcomes.toList(), (System.nanoTime() - start) / 1e6)) }
        }
        return EvalResult(outcomes, (System.nanoTime() - start) / 1e6)
    }

    private companion object {
        const val MAX_TOKENS = 64
    }
}
