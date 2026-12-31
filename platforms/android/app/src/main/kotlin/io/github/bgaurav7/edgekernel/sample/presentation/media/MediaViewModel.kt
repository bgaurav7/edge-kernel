package io.github.bgaurav7.edgekernel.sample.presentation.media

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.agents.ChatCompletionAgent
import io.github.bgaurav7.edgekernel.connectors.ChatCompletionConnector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Attachment {
    val label: String

    class Image(val bytes: ByteArray, val mimeType: String) : Attachment {
        override val label get() = "Image: ${bytes.size / 1024} KB"
    }

    class Audio(val wav: ByteArray) : Attachment {
        override val label get() = "Audio: ${wav.size / 1024} KB"
    }
}

data class MediaUiState(
    val question: String,
    val attachment: Attachment? = null,
    val recording: Boolean = false,
    val running: Boolean = false,
    val answer: String = "",
    val error: String = "",
)

/** One image or clip plus a question. One instance per screen; the screen sets the attachment kind. */
class MediaViewModel(connector: () -> ChatCompletionConnector) : ViewModel() {
    private val kernel by lazy { Kernel.builder().withChatCompletion(connector()).build() } // first ask, off the main thread
    private val recorder = PcmRecorder()
    private var revision = 0 // bumped on every attach, so an answer for a replaced attachment is dropped
    private val _state = MutableStateFlow(MediaUiState(question = ""))
    val state: StateFlow<MediaUiState> = _state.asStateFlow()

    fun init(question: String) {
        if (_state.value.question.isEmpty()) _state.value = _state.value.copy(question = question)
    }

    fun onQuestionChange(text: String) {
        _state.value = _state.value.copy(question = text)
    }

    fun attach(attachment: Attachment) {
        revision++
        _state.value = _state.value.copy(attachment = attachment, answer = "", error = "")
    }

    fun fail(cause: Throwable) {
        _state.value = _state.value.copy(error = "Error: ${cause.message}")
    }

    fun startRecording() {
        runCatching { recorder.start { failure -> viewModelScope.launch { onRecordingEnded(failure) } } }
            .onSuccess { _state.value = _state.value.copy(recording = true, error = "") }
            .onFailure { _state.value = _state.value.copy(error = "Error: ${it.message}") }
    }

    fun stopRecording() {
        if (!_state.value.recording) return
        attach(Attachment.Audio(recorder.stop()))
        _state.value = _state.value.copy(recording = false)
    }

    // The recorder ended by itself (length cap or read failure). A manual stop already cleared `recording`.
    private fun onRecordingEnded(failure: Throwable?) {
        if (!_state.value.recording) return
        if (failure == null) {
            stopRecording()
            return
        }
        recorder.cancel()
        _state.value = _state.value.copy(recording = false, error = "Error: ${failure.message}")
    }

    fun ask() {
        val s = _state.value
        val attachment = s.attachment ?: return
        if (s.question.isBlank() || s.running) return
        _state.value = s.copy(running = true, answer = "", error = "")
        val askedRevision = revision
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val agent = ChatCompletionAgent(kernel)
                    when (attachment) {
                        is Attachment.Image -> agent.history.addUserImage(attachment.bytes, attachment.mimeType)
                        is Attachment.Audio -> agent.history.addUserAudio(attachment.wav)
                    }
                    agent.validateCapabilities()
                    agent.invoke(s.question).result.text
                }
            }
            if (askedRevision != revision) {
                _state.value = _state.value.copy(running = false)
                return@launch
            }
            _state.value = _state.value.copy(
                running = false,
                answer = result.getOrNull() ?: "",
                error = result.exceptionOrNull()?.let { "Error: ${it.message}" } ?: "",
            )
        }
    }

    override fun onCleared() {
        recorder.cancel()
    }
}
