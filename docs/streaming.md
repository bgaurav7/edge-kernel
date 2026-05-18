# Streaming Responses

`ChatCompletionAgent.invokeStreaming` emits tokens as they are generated so your UI can
update in real time. On Android the result is a Kotlin `Flow<StreamChunk>`; on iOS it
is an `AsyncThrowingStream<StreamChunk, Error>`.

Streaming chunks are based on the `StreamChunk` type from `CortexKernelCore`.

---

## StreamChunk (CortexKernelCore)

The canonical streaming token from `CortexKernelCore`:

| Field | Type | Description |
|---|---|---|
| `text` | `String` | Partial text fragment for this chunk. Empty on the final sentinel. |
| `index` | `Int32` | Zero-based chunk sequence number. |
| `finishReason` | `FinishReason?` | Non-null on the last chunk — signals end-of-stream (`stop`, `length`, etc.). |
| `toolCallChunk` | `ToolCallChunk?` | Partial tool-call fragment; concatenate per index before parsing JSON. |
| `metadata` | `Map<String, String>` | Connector-specific key/value pairs; may include usage on the final chunk. |

SDK extension properties added by `CoreExtensions`:

| Extension | Description |
|---|---|
| `isFinal` | `true` when `finishReason != null`. |
| `textDelta` | Convenience alias for `text` on streaming chunks. |

---

## Basic streaming — Android

```kotlin
// Collect in a coroutine scope (e.g. viewModelScope, lifecycleScope)
viewModelScope.launch(Dispatchers.IO) {
    agent.invokeStreaming("Write a haiku about mountains.")
        .collect { chunk ->
            if (!chunk.isFinal) {
                withContext(Dispatchers.Main) {
                    responseText += chunk.textDelta
                }
            }
        }
}
```

---

## Basic streaming — iOS

```swift
Task {
    let stream = try agent.invokeStreaming("Write a haiku about mountains.")
    for try await chunk in stream {
        if !chunk.isFinal {
            await MainActor.run {
                responseText += chunk.textDelta
            }
        }
    }
}
```

---

## Streaming with a prompt template

### Android

```kotlin
val template = KernelPromptTemplate(
    name = "Story",
    template = "Write a short story about {{topic}} in {{genre}} style.",
)

viewModelScope.launch(Dispatchers.IO) {
    agent.invokeStreaming(
        template = template,
        variables = mapOf("topic" to "robots", "genre" to "noir"),
    ).collect { chunk ->
        if (!chunk.isFinal) {
            withContext(Dispatchers.Main) { uiText += chunk.textDelta }
        }
    }
}
```

### iOS

```swift
let template = KernelPromptTemplate(
    name: "Story",
    template: "Write a short story about {{topic}} in {{genre}} style."
)

let stream = try agent.invokeStreaming(
    template: template,
    variables: ["topic": "robots", "genre": "noir"]
)
for try await chunk in stream where !chunk.isFinal {
    await MainActor.run { uiText += chunk.textDelta }
}
```

---

## Stop generation

Cancel the in-flight generation by cancelling the coroutine (Android) or the Task (iOS).
Cancelling the coroutine or task triggers `awaitClose { connector.cancel() }` (Android) and
`onTermination { connector.cancel() }` (iOS) in the streaming bridge, which propagates the
cancel signal to the native C++ layer via `LiteRtLmStreamingContext::cancel()`.

**History policy:** partial text assembled before cancellation is **not** committed to
`ChatHistory`. Only fully completed turns (those that received a terminal `finishReason` chunk)
are committed. The UI may retain the partial text separately for display purposes.

### Android — cancel via Job

```kotlin
var streamJob: Job? = null

fun startStreaming(message: String) {
    streamJob = viewModelScope.launch(Dispatchers.IO) {
        agent.invokeStreaming(message).collect { chunk ->
            if (!chunk.isFinal) withContext(Dispatchers.Main) { uiText += chunk.textDelta }
        }
    }
}

fun stopStreaming() {
    streamJob?.cancel()
    streamJob = null
}
```

### iOS — cancel via Task

```swift
var streamTask: Task<Void, Error>?

func startStreaming(_ message: String) {
    streamTask = Task {
        let stream = try agent.invokeStreaming(message)
        for try await chunk in stream where !chunk.isFinal {
            await MainActor.run { responseText += chunk.textDelta }
        }
    }
}

func stopStreaming() {
    streamTask?.cancel()
    streamTask = nil
}
```

---

## ViewModel integration — Android (Jetpack Compose)

```kotlin
class ChatViewModel(private val agent: ChatCompletionAgent) : ViewModel() {

    private val _messages = MutableStateFlow<List<ChatUiMessage>>(emptyList())
    val messages: StateFlow<List<ChatUiMessage>> = _messages.asStateFlow()

    private val _isStreaming = MutableStateFlow(false)
    val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()

    private var streamJob: Job? = null

    fun send(userMessage: String) {
        if (_isStreaming.value) return
        _messages.update { it + ChatUiMessage(role = "user", text = userMessage) }

        streamJob = viewModelScope.launch(Dispatchers.IO) {
            _isStreaming.value = true
            val buffer = StringBuilder()
            val assistantIndex = _messages.value.size

            _messages.update { it + ChatUiMessage(role = "assistant", text = "") }

            try {
                agent.invokeStreaming(userMessage).collect { chunk ->
                    if (!chunk.isFinal) {
                        buffer.append(chunk.textDelta)
                        withContext(Dispatchers.Main) {
                            _messages.update { msgs ->
                                msgs.toMutableList().also { it[assistantIndex] =
                                    ChatUiMessage("assistant", buffer.toString()) }
                            }
                        }
                    }
                }
            } finally {
                _isStreaming.value = false
            }
        }
    }

    fun stop() {
        streamJob?.cancel()
        streamJob = null
        _isStreaming.value = false
    }
}
```

---

## ViewModel integration — iOS (SwiftUI + @Observable)

```swift
@Observable
final class ChatViewModel {
    var messages: [ChatUiMessage] = []
    var isStreaming = false

    private var streamTask: Task<Void, Error>?
    private let agent: ChatCompletionAgent

    init(agent: ChatCompletionAgent) { self.agent = agent }

    func send(_ userMessage: String) {
        guard !isStreaming else { return }
        messages.append(ChatUiMessage(role: "user", text: userMessage))
        messages.append(ChatUiMessage(role: "assistant", text: ""))
        let assistantIndex = messages.count - 1

        isStreaming = true
        streamTask = Task {
            defer { isStreaming = false }
            let stream = try agent.invokeStreaming(userMessage)
            for try await chunk in stream where !chunk.isFinal {
                await MainActor.run {
                    messages[assistantIndex].text += chunk.textDelta
                }
            }
        }
    }

    func stop() {
        streamTask?.cancel()
        streamTask = nil
        isStreaming = false
    }
}
```

---

## Non-streaming connectors

`ChatCompletionConnector` provides a default `runCompletionStreaming` implementation that
wraps `runCompletion` in a two-chunk stream: one content chunk followed by a final sentinel
`StreamChunk` with `finishReason = .stop`. Non-streaming connectors get automatic
compatibility — no code change required. Override `runCompletionStreaming` for true
token-by-token streaming.

---

## Error handling

### Android

```kotlin
viewModelScope.launch(Dispatchers.IO) {
    try {
        agent.invokeStreaming(message).collect { chunk ->
            if (!chunk.isFinal) withContext(Dispatchers.Main) { uiText += chunk.textDelta }
        }
    } catch (e: CancellationException) {
        // User cancelled — normal, do not show error
        throw e
    } catch (e: Exception) {
        withContext(Dispatchers.Main) { errorMessage = e.message ?: "Streaming failed" }
    }
}
```

### iOS

```swift
streamTask = Task {
    do {
        let stream = try agent.invokeStreaming(message)
        for try await chunk in stream where !chunk.isFinal {
            await MainActor.run { uiText += chunk.textDelta }
        }
    } catch is CancellationError {
        // User cancelled — normal
    } catch {
        await MainActor.run { errorMessage = error.localizedDescription }
    }
}
```

---

## Incremental tool calls

When the model streams tool requests, connectors emit `toolCallChunk` fragments. Use `ToolCallChunkAssembler` to merge fragments by `index`:

### Android

```kotlin
val assembler = ToolCallChunkAssembler()
agent.invokeStreaming("…").collect { chunk ->
    chunk.toolCallChunk?.let { assembler.processChunk(it) }
    if (chunk.isFinal) {
        val toolCalls = assembler.finalizeInference()
        // toolCalls ready for plugin dispatch or UI
    }
}
```

### iOS

```swift
let assembler = ToolCallChunkAssembler()
for try await chunk in try agent.invokeStreaming("…") {
    if let tc = chunk.toolCallChunk { _ = assembler.processChunk(tc) }
    if chunk.isFinal {
        let toolCalls = assembler.finalizeInference()
    }
}
```

`AutoFunctionCalling.executeStreaming` performs this assembly automatically when plugins are registered.

---

## Reconstructing `InferenceResult` from a stream

`StreamChunk` does not carry a `usage` field. The default `runCompletionStreaming` adapter encodes token counts on the **final** chunk metadata:

| Key | Meaning |
|-----|---------|
| `usage.prompt_tokens` | Prompt tokens |
| `usage.completion_tokens` | Completion tokens |
| `usage.total_tokens` | Total tokens |

Helpers (Android `CoreExtensions.kt`, iOS `CoreExtensions.swift`):

- `usageFromStreamingMetadata()` on the final chunk metadata map
- `assembleInferenceResult(text:toolCalls:finishReason:metadata:)` to build an `InferenceResult` after the stream completes

---

## Best practices

- **Always dispatch UI updates to the main thread.** `invokeStreaming` collects on the
  caller's dispatcher; use `withContext(Dispatchers.Main)` (Kotlin) or `MainActor.run`
  (Swift) for state mutations.
- **Re-throw `CancellationException` on Android** — cancellation is not an error; swallowing
  it breaks structured concurrency. The streaming bridge maps `FinishReason.CANCELLED` chunks
  to `CancellationException` automatically; do not wrap them as generic errors.
- **Partial text is not committed to history on cancel.** `ChatCompletionAgent` only commits
  an assistant message when a terminal `finishReason` chunk is received. If generation is
  cancelled mid-stream, only the user message is added to history. The UI is responsible for
  displaying any partial text it has buffered.
- **Use a single `Job` / `Task` reference** per active generation and cancel it on stop.
  Launching multiple overlapping streams against the same agent corrupts history.
