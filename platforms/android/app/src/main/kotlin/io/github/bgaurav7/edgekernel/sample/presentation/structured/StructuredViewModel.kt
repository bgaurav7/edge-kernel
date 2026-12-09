package io.github.bgaurav7.edgekernel.sample.presentation.structured

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.agents.ChatCompletionAgent
import io.github.bgaurav7.edgekernel.connectors.ChatCompletionConnector
import io.github.bgaurav7.edgekernel.sample.domain.PersonCard
import io.github.bgaurav7.edgekernel.sample.domain.PersonSchema
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class StructuredUiState(
    val text: String = "Ada Lovelace is 36 years old and lives in London.",
    val running: Boolean = false,
    val card: PersonCard? = null,
    val error: String = "",
)

/** Free text in, one validated record out: the model is held to a JSON schema. */
class StructuredViewModel(connector: ChatCompletionConnector) : ViewModel() {
    private val kernel = Kernel.builder().withChatCompletion(connector).build()
    private val _state = MutableStateFlow(StructuredUiState())
    val state: StateFlow<StructuredUiState> = _state.asStateFlow()

    fun onTextChange(text: String) {
        _state.value = _state.value.copy(text = text)
    }

    fun run() {
        val text = _state.value.text
        if (text.isBlank() || _state.value.running) return
        _state.value = _state.value.copy(running = true, card = null, error = "")
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val reply = ChatCompletionAgent(kernel)
                        .invokeWithSchema("Extract the person from this text: $text", PersonSchema.JSON_SCHEMA)
                    PersonSchema.parse(reply.result.text).getOrThrow()
                }
            }
            _state.value = _state.value.copy(
                running = false,
                card = result.getOrNull(),
                error = result.exceptionOrNull()?.let { "Error: ${it.message}" } ?: "",
            )
        }
    }
}
