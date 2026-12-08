# Runtime sessions (Tier 2)

The runtime sits between the SDK and LiteRT-LM. It owns sessions, scheduling, device limits and diagnostics. Most apps never touch it: `LiteRtLm.makeChatCompletion(modelPath, settings)` creates and owns a session for you. Use the runtime directly when you want to share a session, set a priority, or cancel a group of requests.

## Sessions

```kotlin
val runtime = EdgeKernelRuntime.getRuntime()
runtime.withSession("model.litertlm") { handle ->
    val connector = LiteRtLm.makeChatCompletion(handle.session, settings)
    connector.runCompletion(history, settings)
}
```

```swift
let runtime = EdgeKernelRuntime.getRuntime()
let result = runtime.withSession(modelPath: "model.litertlm") { handle in
    let connector = LiteRtLm.makeChatCompletion(session: handle.session, settings: settings)
    return connector.runCompletion(history: history, settings: execSettings)
}
```

## Threads

`AgentThread` is one conversation: a session and its history. Several threads can share a process; each keeps its own messages.

```kotlin
AgentThread(runtime, modelPath).use { thread ->
    val connector = LiteRtLm.makeChatCompletion(thread.session, aiSettings)
    val kernel = Kernel.builder().withChatCompletion(connector).build()
    ChatCompletionAgent(kernel, history = thread.history).invoke("Hello")
}
```

```swift
let thread = AgentThread(runtime: runtime, modelPath: modelPath)
defer { thread.close() }
let connector = LiteRtLm.makeChatCompletion(session: thread.session, settings: aiSettings)
let kernel = try Kernel.builder().withChatCompletion(connector).build()
_ = try ChatCompletionAgent(kernel: kernel, history: thread.history).invoke(userMessage: "Hello")
```

- `thread.cancel()` stops requests made through `thread.session` only.
- The runtime keeps at most three models loaded (`LiteRtLmEnginePool` in core); close threads you are done with.

## Device state

Read it from `EdgeKernelRuntime.getRuntime().diagnostics.getSnapshot()`: thermal throttling, memory pressure, battery, background. Limits cannot be set from Kotlin or Swift.

## Rules

- `withSession` closes the session when the block returns or throws. On iOS it also closes if the handle was kept.
- `SessionHandle.close()` closes once. Closing again does nothing.
- `SessionOptions`: `priority` (REALTIME, INTERACTIVE, BACKGROUND), `tag` (a label in diagnostics), `backgroundExecution`, `agentScopeTag`. There is no keep-alive option: models are kept until the pool needs room.

## Cancel

- `session.cancel()` stops that session's running and queued requests. The session stays open and accepts new requests.
- `runtime.cancelAgentScope(tag)` does the same for every session created with that `agentScopeTag`.
- `connector.cancel()` stops the connector's running call.
- Blocking calls (`runCompletion`, text generation) obey all three and return `FinishReason.CANCELLED`. The model stops at its next step, so it may finish the current token batch first. Embeddings cannot be stopped once running.
- After a cancel the next request starts a clean conversation.

## Limits to know

- Up to three models stay loaded. When all three are in use, a fourth session gets no backend (the connector factory returns null) and a line is printed to stderr.
- Blocking calls run on the caller's thread, beside the scheduler worker. They are not queued behind streaming work.
- There is no timeout. Cancel is the only way to stop a hung call.
- A `agentScopeTag` is a name, not a permission. Any code in the same process that knows the tag can cancel the group. The runtime is not a boundary between callers in one app.
- Tool calls requested by the model run automatically. There is no approval hook yet.
- `InferenceSession` and `SessionHandle` are safe to use from any thread; one blocking call per session runs at a time.
