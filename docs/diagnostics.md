# Diagnostics & Model Info

Every `AgentResponse` from `ChatCompletionAgent.invoke` carries an `AgentDiagnostics`
payload with runtime telemetry. All fields are optional — connectors that do not report a
signal leave the corresponding field `null`, ensuring forward compatibility.

---

## AgentDiagnostics

| Field | Type | Description |
|---|---|---|
| `usage` | `TokenUsage?` | Aggregated token counts across all tool-call iterations |
| `toolCalls` | `List<ToolCallRecord>` / `[ToolCallRecord]` | Ordered record of every function invoked |
| `thinking` | `String?` | Chain-of-thought / reasoning content produced before the final answer |
| `timings` | `ExecutionTimings?` | Wall-clock measurements for the invocation |
| `modelInfo` | `ModelInfo?` | Model identifier, display name, and connector attributes (from `CortexKernelCore`) |

---

## TokenUsage

| Field | Type | Description |
|---|---|---|
| `promptTokens` | `Int` | Tokens consumed by the input (history + system instructions) |
| `completionTokens` | `Int` | Tokens generated in the model output |
| `totalTokens` | `Int` | `promptTokens + completionTokens` |

`TokenUsage` supports accumulation via the `+` operator, making it easy to aggregate
across turns or tool iterations.

---

## ExecutionTimings

| Field | Type | Description |
|---|---|---|
| `totalMs` | `Long` / `Int64` | Total wall-clock time for the invocation in milliseconds |
| `iterationCount` | `Int` | Number of `runCompletion` calls (1 + number of tool-call rounds) |

---

## ModelInfo (CortexKernelCore)

`ModelInfo` is the canonical model descriptor from `CortexKernelCore`, returned by
`ChatCompletionConnector.fetchModelInfo()`.

| Field | Type | Description |
|---|---|---|
| `modelId` | `String` | Model identifier reported by the connector |
| `displayName` | `String?` | Human-readable model name |
| `attributes` | `Map<String, String>` / `[String: String]` | Connector-specific metadata (e.g. `connector`, `family`, `backend`, `context_length`) |

> **Migration note:** `ModelMetadata` is deprecated and will be removed in a future release.
> Use `ModelInfo` and `attributes["connector"]` instead of `ModelMetadata.connectorType`.

---

## Basic usage — Android

```kotlin
val response = agent.invoke("Explain the Pythagorean theorem.")

response.diagnostics?.let { d ->
    // Token usage
    println("Prompt tokens:     ${d.usage?.promptTokens}")
    println("Completion tokens: ${d.usage?.completionTokens}")
    println("Total tokens:      ${d.usage?.totalTokens}")

    // Timings
    println("Total time:        ${d.timings?.totalMs} ms")
    println("Iterations:        ${d.timings?.iterationCount}")

    // Model info
    println("Model:             ${response.modelId}")
    println("Connector:         ${d.modelInfo?.attributes?.get("connector")}")

    // Tool calls (non-empty only when plugins triggered)
    d.toolCalls.forEachIndexed { i, record ->
        println("[$i] ${record.call.name}(${record.call.arguments}) → ${record.result}")
    }

    // Thinking / chain-of-thought
    d.thinking?.let { println("Thinking:\n$it") }
}
```

---

## Basic usage — iOS

```swift
let response = try agent.invoke("Explain the Pythagorean theorem.")

if let d = response.diagnostics {
    // Token usage
    print("Prompt tokens:     \(d.usage?.promptTokens ?? 0)")
    print("Completion tokens: \(d.usage?.completionTokens ?? 0)")
    print("Total tokens:      \(d.usage?.totalTokens ?? 0)")

    // Timings
    print("Total time:        \(d.timings?.totalMs ?? 0) ms")
    print("Iterations:        \(d.timings?.iterationCount ?? 0)")

    // Model info
    print("Model:             \(response.modelId ?? "-")")
    print("Connector:         \(d.modelInfo?.attributes["connector"] ?? "-")")

    // Tool calls
    for (i, record) in d.toolCalls.enumerated() {
        print("[\(i)] \(record.call.name)(\(record.call.arguments)) → \(record.result)")
    }

    // Thinking
    if let thinking = d.thinking { print("Thinking:\n\(thinking)") }
}
```

---

## Tool-call log

`AgentResponse.toolCallLog` (also mirrored in `AgentDiagnostics.toolCalls`) lists every
function the model invoked during the tool loop:

### ToolCallRecord

| Field | Type | Description |
|---|---|---|
| `call` | `ToolCall` | The model's request: `name`, `arguments` map |
| `result` | `String` | The string returned by the function handler |

```kotlin
// Android — inspect after an agent invocation with plugins
response.toolCallLog.forEach { record ->
    val args = record.call.arguments.entries.joinToString { "${it.key}=${it.value}" }
    println("Called: ${record.call.name}($args) → ${record.result}")
}
```

```swift
// iOS
for record in response.toolCallLog {
    let args = record.call.arguments.map { "\($0.key)=\($0.value)" }.joined(separator: ", ")
    print("Called: \(record.call.name)(\(args)) → \(record.result)")
}
```

---

## Multi-turn token accumulation

`TokenUsage` supports the `+` operator for accumulating usage across multiple turns:

```kotlin
// Android
var totalUsage = TokenUsage()
repeat(5) { i ->
    val r = agent.invoke("Question $i")
    totalUsage = totalUsage + (r.diagnostics?.usage ?: TokenUsage())
}
println("Session total tokens: ${totalUsage.totalTokens}")
```

```swift
// iOS
var totalUsage = TokenUsage()
for i in 0..<5 {
    let r = try agent.invoke("Question \(i)")
    if let usage = r.diagnostics?.usage {
        totalUsage = totalUsage + usage
    }
}
print("Session total tokens: \(totalUsage.totalTokens)")
```

---

## Displaying diagnostics in the demo app

The demo app shows a Diagnostics tab with:

- **Token usage** — prompt / completion / total
- **Timings** — total ms, iteration count
- **Tool calls** — expandable list of function name, arguments, and result
- **Thinking** — collapsible chain-of-thought content
- **Model info** — connector type and model id

Navigate to the **Diagnostics** tab after any chat response to inspect these values.

---

## Connector support matrix

| Signal | LiteRtLm connector | Stub connector |
|---|---|---|
| Token usage | Reported | Zeros |
| Tool calls | Reported | Reported |
| Thinking content | When model supports it | `null` |
| Timings | Always | Always |
| Model info (`ModelInfo`) | Reported via `fetchModelInfo()` | Partial |

If a connector does not report a signal, the corresponding field is `null` or `0`. Always
guard against `null` when presenting diagnostics in UI.

---

## Best practices

- **Display diagnostics in developer/debug builds only.** Token counts and timing data
  are not meaningful to end users; surface them behind a developer toggle.
- **Accumulate `TokenUsage` across turns** to track session-level costs on remote connectors.
- **Log `iterationCount > 1`** in analytics to identify prompts that trigger deep tool loops —
  a high count may indicate an unclear system instruction or ambiguous plugin descriptions.
- **Guard all `diagnostics` fields.** A field being `null` is not an error; it means the
  connector does not report that signal. Treat non-null as a bonus, not a requirement.
