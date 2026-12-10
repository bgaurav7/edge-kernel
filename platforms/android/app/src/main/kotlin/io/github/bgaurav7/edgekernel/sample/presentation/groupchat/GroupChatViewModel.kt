package io.github.bgaurav7.edgekernel.sample.presentation.groupchat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.agents.ChatCompletionAgent
import io.github.bgaurav7.edgekernel.agents.GroupChat
import io.github.bgaurav7.edgekernel.agents.GroupChatMember
import io.github.bgaurav7.edgekernel.agents.InvokeContext
import io.github.bgaurav7.edgekernel.agents.InvokeFilter
import io.github.bgaurav7.edgekernel.connectors.ChatCompletionConnector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class GroupChatUiState(
    val topic: String = "Should apps run their AI on the phone?",
    val running: Boolean = false,
    val transcript: String = "",
)

private const val TURNS = 4

class GroupChatViewModel(private val connector: ChatCompletionConnector) : ViewModel() {
    private val _state = MutableStateFlow(GroupChatUiState())
    val state: StateFlow<GroupChatUiState> = _state.asStateFlow()
    @Volatile private var chat: GroupChat? = null

    // An invoke filter on every turn: it rewrites the prompt to keep replies short.
    private val shortReplies = InvokeFilter { ctx, next ->
        next(InvokeContext(ctx.prompt + " Answer in at most two sentences.", ctx.options))
    }

    // One shared connector (one runtime session), so only one turn runs at a time.
    private fun member(name: String, role: String) = GroupChatMember(name) {
        val kernel = Kernel.builder().withChatCompletion(connector).withInvokeFilter(shortReplies).build()
        GroupChatMember.Seat(ChatCompletionAgent(kernel, name = name, instructions = "You are $name. $role"))
    }

    fun onTopicChange(topic: String) {
        _state.value = _state.value.copy(topic = topic)
    }

    fun stop() {
        chat?.cancel()
    }

    fun start() {
        val topic = _state.value.topic
        if (topic.isBlank() || _state.value.running) return
        _state.value = _state.value.copy(running = true, transcript = "")
        val group = GroupChat(
            listOf(
                member("Optimist", "You see the upside."),
                member("Skeptic", "You point out the risk."),
            ),
            maxTurns = TURNS,
        )
        chat = group
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    group.run(topic) { turn ->
                        _state.value = _state.value.copy(
                            transcript = _state.value.transcript + "${turn.speaker}: ${turn.text.trim()}\n\n",
                        )
                    }
                }
            } catch (e: Exception) {
                _state.value = _state.value.copy(transcript = _state.value.transcript + "Error: ${e.message}")
            }
            chat = null
            _state.value = _state.value.copy(running = false)
        }
    }
}
