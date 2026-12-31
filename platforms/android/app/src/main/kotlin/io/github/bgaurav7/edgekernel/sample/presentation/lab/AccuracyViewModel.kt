package io.github.bgaurav7.edgekernel.sample.presentation.lab

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.connectors.ChatCompletionConnector
import io.github.bgaurav7.edgekernel.lab.AccuracyResult
import io.github.bgaurav7.edgekernel.lab.Answer
import io.github.bgaurav7.edgekernel.lab.Device
import io.github.bgaurav7.edgekernel.lab.Mmlu
import io.github.bgaurav7.edgekernel.lab.RunHistory
import io.github.bgaurav7.edgekernel.lab.toReportJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AccuracyUiState(
    val count: Int = 10,
    val running: Boolean = false,
    val status: String = "",
    val result: AccuracyResult? = null,
    val report: String = "",
    val error: String = "",
)

/** Ask MMLU questions one at a time; the letter in each reply is the answer. Stops at the question count or the time cap. */
class AccuracyViewModel(
    private val connector: ChatCompletionConnector,
    private val context: Context,
    private val history: RunHistory,
) : ViewModel() {
    private val kernel by lazy { Kernel.builder().withChatCompletion(connector).build() }
    private val _state = MutableStateFlow(AccuracyUiState())
    val state: StateFlow<AccuracyUiState> = _state.asStateFlow()
    private var job: Job? = null

    fun setCount(n: Int) = _state.update { it.copy(count = n) }
    fun stop() { job?.cancel() }

    fun run() {
        val count = _state.value.count
        if (_state.value.running) return
        _state.update { it.copy(running = true, result = null, report = "", error = "", status = "Loading model…") }
        job = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { measure(count) }
                finish(result, timedOut = result.timedOut)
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

    private suspend fun measure(count: Int): AccuracyResult {
        val questions = Mmlu.parse(context.assets.open("mmlu_subset.json").bufferedReader().use { it.readText() }).take(count)
        val answers = mutableListOf<Answer>()
        val start = System.nanoTime()
        var timedOut = false
        for ((i, q) in questions.withIndex()) {
            if ((System.nanoTime() - start) / 1e6 > TIME_CAP_MS) { timedOut = true; break }
            _state.update { it.copy(status = "Question ${i + 1}/${questions.size}…") }
            val reply = askOnce(kernel, Mmlu.prompt(q), MAX_TOKENS)
            answers += Answer(q, reply, Mmlu.extractLetter(reply))
            _state.update { it.copy(result = AccuracyResult(answers.toList(), questions.size, (System.nanoTime() - start) / 1e6, false)) }
        }
        return AccuracyResult(answers, questions.size, (System.nanoTime() - start) / 1e6, timedOut)
    }

    private suspend fun finish(result: AccuracyResult, timedOut: Boolean) {
        val now = System.currentTimeMillis()
        val report = result.toReportJson(Device.snapshot(context), connector.fetchModelInfo().modelId, "AUTO", now)
        withContext(Dispatchers.IO) { history.save("accuracy", now, "${result.correct}/${result.answered} correct", report) }
        _state.update { it.copy(result = result, report = report, status = if (timedOut) "Stopped at the time cap" else "Done") }
    }

    private companion object {
        const val MAX_TOKENS = 8
        const val TIME_CAP_MS = 30 * 60 * 1000.0 // shortcut: a fixed 30 minute cap, make it a setting if slow devices need more
    }
}
