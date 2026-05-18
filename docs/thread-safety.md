# Thread Safety — Android & iOS

This document describes the threading model and concurrency guarantees for `CortexKernel` on both platforms.

---

## `ChatCompletionAgent` — not concurrency-safe

**`ChatCompletionAgent` is not safe for concurrent invocations unless externally synchronized.**

The agent holds a single `ChatHistory` that is mutated on every `invoke` or `invokeStreaming` call. Calling these methods from multiple threads or coroutines simultaneously races on this internal state and produces undefined behaviour.

| Platform | Risk |
|---|---|
| Android | `invoke()` from multiple coroutines → concurrent writes to `ChatHistory` |
| iOS | `invoke()` from concurrent `Task`s → data race on `ChatHistory` |

### Correct: one agent per conversation

```kotlin
// Android — one agent per ViewModel / conversation
class ChatViewModel : ViewModel() {
    private val agent = ChatCompletionAgent(kernel = kernel, instructions = "…")

    fun send(text: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val response = agent.invoke(text)   // sequential; no concurrent access
            // update UI on Dispatchers.Main
        }
    }
}
```

```swift
// iOS — one agent per view / session
final class ChatViewModel: ObservableObject {
    private let agent = ChatCompletionAgent(kernel: kernel, instructions: "…")

    func send(_ text: String) {
        Task {
            let response = try agent.invoke(text)
            await MainActor.run { self.messages.append(response.text) }
        }
    }
}
```

### Correct: one agent per task for parallel sessions

```kotlin
// Android — independent agents for parallel sessions
val sessions = (1..4).map {
    ChatCompletionAgent(kernel = kernel, instructions = "Session $it")
}
sessions.forEach { agent ->
    scope.launch(Dispatchers.IO) { agent.invoke("start") }
}
```

```swift
// iOS — independent agents for parallel sessions
let sessions = (1...4).map { ChatCompletionAgent(kernel: kernel) }
await withTaskGroup(of: Void.self) { group in
    for agent in sessions {
        group.addTask { _ = try? agent.invoke("start") }
    }
}
```

---

## Blocking calls must run off the main thread

### Android

`invoke()` performs synchronous on-device inference and **blocks the calling thread**. Always dispatch to `Dispatchers.IO`:

```kotlin
// ✅ Correct
viewModelScope.launch(Dispatchers.IO) {
    val response = agent.invoke("Hello")
}

// ✅ Also correct — suspend convenience overload dispatches to IO automatically
viewModelScope.launch {
    val response = agent.invoke("Hello")  // suspend fun invoke(input: String)
}

// ❌ Never call on the main thread
val response = agent.invoke("Hello")  // blocks UI → ANR
```

### iOS

`invoke()` is a synchronous throwing function. Wrap it in `Task.detached` or a non-isolated async function to run off the main actor:

```swift
// ✅ Correct — detached task runs off main actor
Task.detached(priority: .userInitiated) {
    let response = try agent.invoke("Hello")
    await MainActor.run { update(response) }
}

// ✅ Also correct — already in a background task context
Task {
    let response = try await Task.detached { try agent.invoke("Hello") }.value
}
```

---

## `reset()` — start a fresh conversation

`reset()` is safe to call from the same thread that owns the agent. It clears accumulated history; the `instructions` property is retained and re-injected on the next call.

```kotlin
agent.reset()   // Android
```

```swift
agent.reset()   // iOS
```

**Do not call `reset()` concurrently with an in-flight `invoke` or `invokeStreaming`.**

---

## Cancellation

### Android

Cancelling the coroutine scope that collects `invokeStreaming` propagates a `CancellationException` into the flow. `awaitClose { cancel() }` in the streaming bridge then calls `connector.cancel()` which propagates to the native C++ layer. The native context emits a `FinishReason.CANCELLED` terminal chunk before `onError`; the bridge maps this to `CancellationException` automatically.

```kotlin
val job = viewModelScope.launch(Dispatchers.IO) {
    agent.invokeStreaming("tell me a story").collect { chunk ->
        // update UI
    }
}
job.cancel()   // → awaitClose → connector.cancel() → native cancel
```

**History policy:** partial text assembled before cancellation is **not** committed to `ChatHistory`. Only turns that received a terminal `finishReason` chunk are committed.

### iOS

Cancelling the parent `Task` propagates `CancellationError` into the `AsyncThrowingStream`. The `onTermination` handler calls `connector.cancel()`, which propagates to native. The AFC loop checks `Task.checkCancellation()` before each connector round-trip and before tool execution.

```swift
let task = Task {
    for try await chunk in try agent.invokeStreaming("tell me a story") {
        update(chunk)
    }
}
task.cancel()   // → onTermination → connector.cancel() → native cancel
```

**History policy:** same as Android — partial text is not committed on cancel.

**Note:** Native inference may complete its current decode batch before stopping. Cancellation latency is bounded and measurable via `cancel_to_idle_ms` in the bench cancel flow.

---

## Summary table

| Concern | Android | iOS |
|---|---|---|
| Safe for concurrent `invoke`? | ❌ No | ❌ No |
| Blocking call dispatcher | `Dispatchers.IO` | `Task.detached` / non-isolated async |
| Suspension-friendly overload | `suspend fun invoke(input: String)` | `invoke()` is synchronous; wrap in `Task` |
| Cancellation mechanism | `Job.cancel()` → `CancellationException` | `Task.cancel()` → `CancellationError` |
| Native inference abort | Not immediate | Not immediate |

---

## See also

- [`docs/concurrency.md`](concurrency.md) — iOS-specific concurrency patterns
- [`docs/streaming.md`](streaming.md) — streaming UI integration and stop-generation
