# CortexKernel Architecture

## Overview

`CortexKernel` is the public orchestration SDK. All heavy computation (model inference,
tokenisation, memory management) runs inside `cortexkernel-core` — a C++ library accessed
through Gluecodium-generated Kotlin and Swift bindings.

```
┌──────────────────────────────────────────────────────────┐
│                     Your Application                     │
└────────────────────────┬─────────────────────────────────┘
                         │ imports
┌────────────────────────▼─────────────────────────────────┐
│                    CortexKernel SDK                       │
│                                                           │
│  KernelBuilder → CortexKernel                            │
│       ├── PluginRegistry  ←→ KernelFunction / @Tool      │
│       ├── ServiceRegistry ←→ ChatCompletionConnector     │
│       └── ChatHistory                                     │
│                                                           │
│  ChatCompletionAgent                                      │
│       └── AutoFunctionCalling (tool loop)                │
│                                                           │
│  KernelPromptTemplate                                     │
└────────────────────────┬─────────────────────────────────┘
                         │ api(cortexkernel-core)
┌────────────────────────▼─────────────────────────────────┐
│                  cortexkernel-core                        │
│                                                           │
│  LimeIDL → Gluecodium → Kotlin/Swift bindings            │
│  C++ engine: LiteRT-LM inference, memory, tokeniser      │
│                                                           │
│  Android: SDK → Core AAR; demo adds AiLiteRtLm AAR      │
│  iOS:     XCFrameworks (same modules)                    │
└──────────────────────────────────────────────────────────┘
```

---

## Module Responsibilities

### `kernel/`

| Type | Responsibility |
|------|----------------|
| `CortexKernel` | Execution context. Owns the plugin and service registries. Entry-point for function invocation. |
| `KernelBuilder` | Fluent builder entry-point (`CortexKernel.builder()`). |
| `ServiceRegistry` | Typed service locator. Resolves connectors and other infrastructure by type and optional id. |
| `KernelFactory` | Convenience factory (`createWithConnector`) for single-connector kernels. |

### `agents/`

| Type | Responsibility |
|------|----------------|
| `ChatCompletionAgent` | Stateful conversation loop. Maintains internal `ChatHistory`. Delegates inference to the `ChatCompletionConnector` resolved from `ServiceRegistry`. Drives the tool-call loop via `AutoFunctionCalling` when plugins are registered. |
| `AgentResponse` | Return value of `invoke`: final text, tool-call log, optional diagnostics. |
| `AgentInvokeOptions` | Per-call settings: `ExecutionSettings`, `maxToolIterations`. |

### `plugins/`

| Type | Responsibility |
|------|----------------|
| `Plugin` | Named, self-contained collection of `KernelFunctionDefinition`s. |
| `KernelFunctionDefinition` | Named, typed function + metadata + handler. Built with the `kernelFunction(…)` DSL (Kotlin) or constructed directly (Swift). |
| `KernelFunctionMetadata` | Name, description, plugin name. Sent to the LLM as a tool schema. |
| `KernelParameterMetadata` | Name and description of a single parameter. |
| `PluginRegistry` | Indexes plugins and functions by name. Used by `AutoFunctionCalling` to dispatch tool calls. |
| `FunctionResult` | Success or failure return from a function handler. |

### `history/`

| Type | Responsibility |
|------|----------------|
| `ChatHistory` | Ordered list of `ChatMessage`s (from `CortexKernelCore`). Provides ergonomic helpers (`addUserMessage`, `addAssistantMessage`, etc.). |
| `ChatMessage` | Canonical type from `CortexKernelCore`. Holds `role: ChatRole`, `parts: [ContentPart]`, `toolResults`, and `metadata`. |

**History Ownership (Mutation Rules):**
To ensure consistency across complex tool-calling loops, CortexKernel defines strict ownership of `ChatHistory` writes:
- **Assistant/Tool Messages**:
  - When **plugins are registered**, `AutoFunctionCalling` is the **single writer** to history for assistant and tool rows. It appends prefatory text, tool requests, and function results. `ChatCompletionAgent` does NOT mutate history in this path.
  - When **no plugins** are registered, `ChatCompletionAgent` appends the final assistant message after inference completes.
- **User/System Messages**: Always managed by the `ChatCompletionAgent` (or explicitly by the caller).

### `templates/`

| Type | Responsibility |
|------|----------------|
| `KernelPromptTemplate` | `{{variable}}` interpolation. `render(variables)` returns the final prompt string. `variables` property lists all declared placeholders. |
| `PromptVariable` | (Android) Metadata for a template variable. |

### `connectors/`

All canonical types are sourced from `CortexKernelCore` (generated by Gluecodium from LimeIDL).
`CortexKernel` re-exports them via typealiases (`CoreTypeAliases.kt` on Android;
direct `public typealias` declarations in `ChatCompletionConnector.swift` on iOS) and adds
ergonomic extensions via `CoreExtensions.kt` / `CoreExtensions.swift`.

| Type | Origin | Responsibility |
|------|--------|----------------|
| `ChatCompletionConnector` | `CortexKernelCore` | Platform-neutral interface: `runCompletion`, `runCompletionStreaming`, `fetchModelInfo`. |
| `EmbeddingConnector` | `CortexKernelCore` | Embedding generation interface. |
| `ExecutionSettings` | `CortexKernelCore` | Inference parameters: temperature, maxTokens, topP, tools, toolChoice, constrainedDecoding, enableThinking, stopSequences. |
| `InferenceResult` | `CortexKernelCore` | Single-turn result: text, finishReason, toolCalls, usage, metadata. |
| `StreamChunk` | `CortexKernelCore` | Streaming token chunk: text, index, finishReason. Extensions add `isFinal`, `textDelta`. |
| `ChatMessage` | `CortexKernelCore` | Message with role, ContentPart list, toolResults, metadata. |
| `ToolCall` / `ToolDefinition` / `ToolResult` | `CortexKernelCore` | Tool invocation, schema, and result. |
| `TokenUsage` | `CortexKernelCore` | Prompt / completion / total token counts. Supports `+` accumulation. |
| `ModelInfo` | `CortexKernelCore` | Model identifier, display name, and attribute map. |
| `FinishReason` | `CortexKernelCore` | Stop reason: `stop`, `length`, `toolCall`, `contentFilter`, `other`. |

#### Cross-Platform Streaming Type Parity

| Concept | Android | iOS |
|---------|---------|-----|
| Connector-level chunk | `StreamChunk` (Core) | `StreamChunk` (Core) |
| Agent-level chunk | `StreamChunk` (Core) | `StreamChunk` (Core) |
| Agent stream return type | `Flow<StreamChunk>` | `AsyncThrowingStream<StreamChunk, Error>` |

`StreamChunk` (Core) is used directly at all layers. Extensions in `CortexKernel` add `isFinal` and `textDelta` (iOS) for UI convenience.

### Connector interfaces and streaming extensions

`ChatCompletionConnector` and `EmbeddingConnector` are **defined in CortexKernelCore** (Gluecodium). The orchestration SDK does not redefine them.

- **Registration**: Pass Core connector implementations directly to `KernelBuilder.withChatCompletion` / `withEmbeddings` (e.g. `LiteRtLmConnectorFactory.chatCompletion(modelPath)`).
- **Android imports**: Re-exported typealiases under `com.cortexswarm.cortexkernel.connectors` for ergonomic imports.
- **Streaming**: Core uses callback-based `StreamingListener`. The SDK adds extensions only:
  - Android: `ChatCompletionConnector.runCompletionStreamingFlow()` → `Flow<StreamChunk>`
  - iOS: `ChatCompletionConnector.runCompletionStreaming()` → `AsyncThrowingStream<StreamChunk, Error>`
- **Native load**: Optional modules (LiteRT-LM) load JNI inside factory methods; apps must not call `System.loadLibrary` directly.

### ChatHistory Tool Call Metadata Convention

The `ChatHistory` stores canonical `ChatMessage` objects. To preserve tool-call intent across turns without modifying the provider-agnostic Core `ChatMessage` structure, CortexKernel uses a metadata convention:

- **Metadata key**: `toolCalls` (`MetadataKeys.TOOL_CALLS` in Lime). This is **not** the LiteRT/OpenAI message field `tool_calls` (`JsonKeys.TOOL_CALLS`).
- **Metadata value**: A JSON **array** string (not a message object wrapping a `tool_calls` property).
- **Element shape** (encoded by `ChatHistory.addAssistantWithToolCallsMessage` on Android and iOS): each element is an object with `id`, `name`, and `arguments`, where `arguments` is a flat object of string key/value pairs (tool parameter values as strings).
- **Role**: Attached to `assistant` messages that requested tools, alongside optional text `ContentPart`s.

Example value stored under `metadata["toolCalls"]`:

```json
[
  {
    "id": "call_1",
    "name": "Weather.getForecast",
    "arguments": {"city": "Mumbai", "units": "celsius"}
  }
]
```

**Consumer behavior:** On-device LiteRT-LM (`LiteRtLmChatMapping`) parses this array from `ChatMessage.metadata` and, when building the assistant turn for the model, places it on the wire under `JsonKeys.TOOL_CALLS` (`"tool_calls"`) as proper LiteRT message JSON. SDK history encoding and model wire JSON therefore use different key namespaces by design: camelCase `MetadataKeys` on `ChatMessage.metadata`, snake_case `JsonKeys` inside serialized model messages.

This allows connectors to reconstruct the full multi-turn context (including tool results) when building native prompt payloads for on-device or remote backends.

### `diagnostics/`

| Type | Origin | Responsibility |
|------|--------|----------------|
| `AgentDiagnostics` | `CortexKernel` | Runtime diagnostics attached to `AgentResponse`. Aggregates `TokenUsage` (Core), `ModelInfo` (Core), `ExecutionTimings`, thinking content, and tool-call log. |
| `TokenUsage` | `CortexKernelCore` | Prompt / completion / total tokens. Supports accumulation via `+` (defined in `CoreExtensions`). |
| `ModelInfo` | `CortexKernelCore` | Model identifier, display name, and connector attributes. |
| `ExecutionTimings` | `CortexKernel` | Total wall-clock ms and iteration count for an invocation. |

### Registration

```kotlin
// Android
val kernel = CortexKernel.builder()
    .withChatCompletion(chatConnector)
    .withEmbeddings(embeddingConnector)
    .build()
```

```swift
// iOS
let kernel = CortexKernel.builder()
    .withChatCompletion(chatConnector)
    .withEmbeddings(embeddingConnector)
    .build()
```

---

## Data Flow — Single Invocation

```
agent.invoke("What's the weather in Mumbai?")
  │
  ├── history.addUserMessage(...)
  │
  ├── connector = kernel.getRequiredService<ChatCompletionConnector>()
  │
  ├── [plugins registered?]
  │     YES → AutoFunctionCalling.execute(history, connector, plugins, settings)
  │             ├── connector.runCompletion(messages, settings+toolDefs)
  │             ├── [tool calls in result?]
  │             │     YES → history.addAssistantWithToolCallsMessage(toolCalls, text)
  │             │           → invoke each via PluginRegistry → history.addToolResultMessage(...)
  │             │           → repeat
  │             │     NO  → history.addAssistantMessage(text) → return Outcome
  │     NO  → connector.runCompletion(history.messages, settings)
  │           → history.addAssistantMessage(text)
  │
  └── AgentResponse(text, toolCallLog, diagnostics)
```

---

## Data Flow — Streaming Invocation

```
agent.invokeStreaming("Tell me a story.")
  │
  ├── [returns Flow<StreamChunk> (Kotlin) or AsyncThrowingStream<StreamChunk, Error> (Swift)]
  │
  ├── [plugins registered?]
  │     YES → AutoFunctionCalling.executeStreaming(history, connector, plugins, settings)
  │             ├── [iteration loop]
  │             │     ├── connector.runCompletionStreaming(...) → emit chunks
  │             │     ├── [finishReason == TOOL_CALL?]
  │             │     │     YES → history.addAssistantWithToolCallsMessage(toolCalls, assembled)
  │             │     │           → invoke plugins → history.addToolResultMessage(...)
  │             │     │           → next iteration
  │             │     │     NO  → history.addAssistantMessage(assembled) → return
  │     NO  → connector.runCompletionStreaming(history.messages, settings)
  │           → assemble stream; on completion: history.addAssistantMessage(...)
  │
  └── stream terminated
```

### Connector-level streaming helpers

Kotlin (`runCompletionStreamingFlow`) wraps JNI/native callbacks in a `callbackFlow` on `Dispatchers.IO`. Native connectors may call `onComplete` synchronously before `runCompletionStreaming` returns; the Flow still receives every chunk.

```kotlin
connector.runCompletionStreamingFlow(messages, settings).collect { chunk ->
    if (!chunk.isFinal) print(chunk.text)
}
```

Swift (`runCompletionStreaming` / `runCompletionStreamingAsync`) exposes the same pattern:

```swift
for try await chunk in connector.runCompletionStreamingAsync(history: messages, settings: settings) {
    if !chunk.isFinal { print(chunk.text, terminator: "") }
}
```

Agent-level aliases: `ChatCompletionAgent.invokeStreamingFlow` (Kotlin) delegates to `invokeStreaming`.

### Cancellation

CortexKernel supports prompt, end-to-end cancellation of in-flight inference:
1. **Trigger**: SDK-layer cancellation (e.g. `Flow` cancellation on Android, `Task.cancel()` on iOS) calls `ChatCompletionConnector.cancel()`.
2. **Session**: `LiteRtLmChatSession::cancel_active_stream()` is invoked. It captures the active `LiteRtLmStreamingContext` and notifies the native engine.
3. **Native**: `Conversation::CancelProcess()` interrupts the LiteRT-LM inference loop immediately.
4. **Completion**: The context emits a final `StreamChunk` with `FinishReason.CANCELLED`, followed by an `on_error` signal to the listener.

*Note: To avoid deadlocks during setup, the native `pre_terminate_fn` re-acquires the session mutex. Callers must ensure cancellation is triggered outside the main session lock.*

---

## Dependency Wiring

### Android — AAR via `mavenLocal()`

`cortexkernel-core` publishes three AARs under Maven group `com.cortexswarm.cortexkernel`.
Publish once, then Gradle resolves them like any remote dependency:

```bash
cd cortexkernel-core/platforms/android
./gradlew publishToMavenLocal
```

`settings.gradle.kts` lists `mavenLocal()` first so locally published AARs take precedence:

```kotlin
repositories {
    mavenLocal()   // resolves cortexkernel-core AARs
    google()
    mavenCentral()
}
```

The `:CortexKernel` module re-exports **only** `CortexKernelCore` via `api`. Runtime
implementations are optional dependencies of the consuming app:

| Module | Role |
|--------|------|
| `CortexKernelCore` | Required — canonical AI types and Core connector interfaces |
| `CortexKernelAiLiteRtLm` | Optional — on-device LiteRT-LM via `LiteRtLmConnectorFactory` |
| `CortexKernelMemory` | Optional — reserved for future `MemoryStore` implementations |

Demo apps (`platforms/android/app`, `CortexKernelDemo`) depend on Core + LiteRT-LM and register
**Core connector implementations** from `LiteRtLmConnectorFactory` directly on `KernelBuilder`.

### iOS — SPM binary package

`CortexKernel/Package.swift` links only `CortexKernelCoreKit`. Demo and production apps add
optional packages as needed:

```swift
.package(path: "../../../../cortexkernel-core/platforms/ios/CortexKernelCore")
.package(path: "../../../../cortexkernel-core/platforms/ios/CortexKernelAiLiteRtLm")
```

Add **`Kit` products** to the app target (e.g. `CortexKernelCoreKit`,
`CortexKernelAiLiteRtLmKit`). **`import` in Swift:** `CortexKernelCore` for shared types;
`CortexKernelAiLiteRtLmKit` when using `LiteRtLmConnectorFactory`; Gluecodium connector
types can use `import CortexKernelAiLiteRtLm` when the Kit product is linked. See
`cortexkernel-core/CONVENTIONS.md` §7.

Build xcframeworks first:

```bash
cd cortexkernel-core && make ios
```

---

## Key Design Principles

1. **Core types are canonical** — `CortexKernelCore` owns all provider-agnostic AI contracts
   (`ChatMessage`, `InferenceResult`, `StreamChunk`, `ToolCall`, `TokenUsage`, `ModelInfo`, etc.).
   `CortexKernel` never duplicates these types; it re-exports them via typealiases and enriches
   them with ergonomic extensions.
2. **Thin orchestration layer** — all heavy computation runs in `cortexkernel-core`.
   `CortexKernel` glues components together and defines the developer-facing API.
3. **Platform parity** — Kotlin and Swift APIs mirror each other's shape so documentation
   and samples stay consistent across platforms.
4. **No blocking calls in async pipelines** — streaming inference uses `Flow<StreamChunk>`
   (Kotlin) and `AsyncThrowingStream<StreamChunk, Error>` (Swift).
5. **Plugin isolation** — plugins are invoked through a narrow
   `KernelFunction → FunctionResult` boundary; they never hold kernel references.
6. **Clean canonical types** — legacy compatibility stubs (`ModelMetadata`, `StreamingChunk`)
   were removed; all SDK code uses Core-generated types directly.
