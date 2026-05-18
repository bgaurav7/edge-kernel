# Concurrency Guide — iOS (Swift)

This guide covers the thread-safety contract, recommended usage patterns, and `Sendable` requirements for CortexKernel on iOS.

---

## `ChatCompletionAgent` thread-safety contract

`ChatCompletionAgent` is **not safe for concurrent invocations** without external synchronization.

- The agent maintains a mutable internal `ChatHistory`. Calling `invoke` or `invokeStreaming` from multiple concurrent `Task`s races on this state.
- The recommended pattern is **one agent per conversation / task**.

```swift
// ✅ Correct — one agent, one conversation, sequential calls
let agent = ChatCompletionAgent(kernel: kernel, instructions: "…")

Task {
    let r1 = try agent.invoke("Hello")    // turn 1
    let r2 = try agent.invoke("Follow up") // turn 2
}

// ❌ Incorrect — concurrent calls on the same agent
Task { let _ = try agent.invoke("A") }
Task { let _ = try agent.invoke("B") }  // data race on history
```

To start a fresh conversation, call `agent.reset()`:

```swift
agent.reset()   // clears history; instructions are retained and re-injected on next call
```

---

## One agent per task

For multi-user or multi-session scenarios, create a separate `ChatCompletionAgent` for each independent conversation:

```swift
struct Session {
    let agent: ChatCompletionAgent
    init(kernel: CortexKernel) {
        agent = ChatCompletionAgent(kernel: kernel, instructions: "You are a helpful assistant.")
    }
}

let sessionA = Session(kernel: kernel)
let sessionB = Session(kernel: kernel)

async let a = sessionA.agent.invoke("Hello from A")
async let b = sessionB.agent.invoke("Hello from B")
let (rA, rB) = try await (a, b)
```

---

## `@MainActor` for UI code

Inference happens off the main thread via the connector. Update UI state on the main actor:

```swift
Task {
    let response = try await Task.detached(priority: .userInitiated) {
        try agent.invoke("Hello")
    }.value

    await MainActor.run {
        self.displayText = response.text   // safely update @State / @Published
    }
}
```

For streaming:

```swift
Task {
    for try await chunk in try agent.invokeStreaming("Tell me a story") {
        if !chunk.isFinal {
            await MainActor.run { self.partialText += chunk.textDelta }
        }
    }
}
```

---

## `Sendable` requirements for connectors and plugins

All objects passed across actor boundaries must conform to `Sendable`. Custom connectors and plugins should be marked accordingly:

```swift
// Custom connector — mark @unchecked Sendable if internal state is manually protected.
final class MyConnector: ChatCompletionConnector, @unchecked Sendable {
    // Use locks or actors internally if mutable state is shared.
    func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult { … }
}
```

For stateless connectors (no mutable fields), plain `Sendable` conformance is sufficient:

```swift
final class EchoConnector: ChatCompletionConnector, Sendable {
    func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
        InferenceResult(text: "Echo")
    }
}
```

---

## Cancellation semantics

- `invokeStreaming` returns an `AsyncThrowingStream`. Cancelling the enclosing `Task` propagates a `CancellationError` into the stream.
- The `onTermination` handler on the `AsyncThrowingStream` calls `connector.cancel()`, which propagates to the native `LiteRtLmStreamingContext::cancel()`.
- The native context emits a terminal chunk with `FinishReason.CANCELLED` before `on_error`, allowing the bridge to map it to `CancellationError` (Swift) without string matching.
- The AFC loop calls `Task.checkCancellation()` before each connector round-trip and before tool execution, so cancellation is respected promptly between iterations.
- Native (C++) inference may complete its current decode batch before stopping; cancellation latency is bounded by that batch duration. Use `cancel_to_idle_ms` from the bench app to measure this on target hardware.
- **History policy:** partial text is **not** committed to history on cancel. Only turns that received a terminal `finishReason` chunk are committed. The user message is always added before the connector call and is not rolled back.

```swift
let streamTask = Task {
    for try await chunk in try agent.invokeStreaming("Long story…") {
        updateUI(chunk)
    }
}

// Cancel on button tap:
streamTask.cancel()
```

---

## Approachable concurrency settings

The demo Xcode project enables `SWIFT_APPROACHABLE_CONCURRENCY = YES` and `SWIFT_DEFAULT_ACTOR_ISOLATION = MainActor`, which makes all types `@MainActor` by default. In this mode:

- Views and ViewModels are `@MainActor` automatically.
- Blocking connector calls must be dispatched off the main actor using `Task.detached` or a non-isolated async function.
- The SDK's `ChatCompletionAgent` and `AutoFunctionCalling` are `@unchecked Sendable` and safe to call from any context.

---

## See also

- [`docs/thread-safety.md`](thread-safety.md) — cross-platform thread-safety reference
- [`docs/streaming.md`](streaming.md) — streaming UI integration patterns
