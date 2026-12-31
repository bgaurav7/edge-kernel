package io.github.bgaurav7.edgekernel.sample.presentation.planner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.connectors.ChatCompletionConnector
import io.github.bgaurav7.edgekernel.planning.PlanningException
import io.github.bgaurav7.edgekernel.planning.SequentialPlanner
import io.github.bgaurav7.edgekernel.plugins.FunctionFilter
import io.github.bgaurav7.edgekernel.sample.domain.plugins.EchoPlugin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PlannerUiState(
    val goal: String = "Reverse the word \"edge\", then count the words in \"edge kernel on device\".",
    val running: Boolean = false,
    val output: String = "",
)

class PlannerViewModel(connector: ChatCompletionConnector) : ViewModel() {
    // The function filter sees every planned step, the same as it sees a tool call in chat.
    private val seen = mutableListOf<String>()
    private val kernel = Kernel.builder()
        .withChatCompletion(connector)
        .withPlugin(EchoPlugin.plugin)
        .withFunctionFilter(FunctionFilter { call, next -> synchronized(seen) { seen += call.name }; next(call) })
        .build()
    private val _state = MutableStateFlow(PlannerUiState())
    val state: StateFlow<PlannerUiState> = _state.asStateFlow()

    fun onGoalChange(goal: String) {
        _state.value = _state.value.copy(goal = goal)
    }

    // Every step is approved: the only tools are the demo ones, which just transform text.
    fun run() {
        val goal = _state.value.goal
        if (goal.isBlank() || _state.value.running) return
        _state.value = _state.value.copy(running = true, output = "")
        viewModelScope.launch {
            val output = try {
                withContext(Dispatchers.IO) { describe(SequentialPlanner(kernel) { true }.createAndRun(goal)) }
            } catch (e: PlanningException) {
                "No plan: ${e.message}"
            } catch (e: Exception) {
                "Error: ${e.message}"
            }
            _state.value = _state.value.copy(running = false, output = output)
        }
    }

    private fun describe(outcome: io.github.bgaurav7.edgekernel.planning.PlanOutcome): String {
        val plan = outcome.plan.steps.mapIndexed { i, s -> "${i + 1}. ${s.tool} ${s.arguments}" }
        val results = outcome.results.map { "${it.step.tool} → ${it.result}" }
        val filtered = synchronized(seen) { seen.size.also { seen.clear() } }
        return "Plan\n${plan.joinToString("\n")}\n\nResults\n${results.joinToString("\n")}\n\n" +
            "Function filter saw $filtered call(s)." + if (outcome.failed) "\nStopped at the first error." else "\nDone."
    }
}
