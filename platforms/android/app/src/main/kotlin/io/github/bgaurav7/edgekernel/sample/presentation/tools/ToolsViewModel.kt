package io.github.bgaurav7.edgekernel.sample.presentation.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.agents.ChatCompletionAgent
import io.github.bgaurav7.edgekernel.connectors.ChatCompletionConnector
import io.github.bgaurav7.edgekernel.sample.domain.ToolApproval
import io.github.bgaurav7.edgekernel.sample.domain.plugins.EchoPlugin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ToolsUiState(
    val prompt: String = "Use your tool to reverse the word \"edge\".",
    val running: Boolean = false,
    val output: String = "",
)

class ToolsViewModel(connector: ChatCompletionConnector) : ViewModel() {
    val approval = ToolApproval()
    private val kernel = Kernel.builder()
        .withChatCompletion(connector)
        .withPlugin(EchoPlugin.plugin)
        .withFunctionFilter(approval.filter)
        .build()
    private val _state = MutableStateFlow(ToolsUiState())
    val state: StateFlow<ToolsUiState> = _state.asStateFlow()

    fun onPromptChange(prompt: String) {
        _state.value = _state.value.copy(prompt = prompt)
    }

    override fun onCleared() {
        approval.close()
    }

    fun run() {
        val prompt = _state.value.prompt
        if (prompt.isBlank() || _state.value.running) return
        _state.value = _state.value.copy(running = true, output = "")
        viewModelScope.launch {
            val output = try {
                withContext(Dispatchers.IO) {
                    // A new agent each time: this screen shows one request, not a conversation.
                    val response = ChatCompletionAgent(kernel).invoke(prompt)
                    val log = response.toolCallLog.joinToString("") { "${it.call.name} → ${it.result}\n" }
                    log + response.result.text
                }
            } catch (e: Exception) {
                "Error: ${e.message}"
            }
            _state.value = _state.value.copy(running = false, output = output)
        }
    }
}
