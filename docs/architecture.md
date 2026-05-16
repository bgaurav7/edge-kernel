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
│  Android: AAR (CortexKernelCore, Memory, AiLiteRtLm)    │
│  iOS:     XCFrameworks (same modules)                    │
└──────────────────────────────────────────────────────────┘
```

---

## Module Responsibilities

### `kernel/`

| Type | Responsibility |
|------|----------------|
| `CortexKernel` | Execution context. Owns the plugin and service registries. Entry-point for function invocation. |
| `KernelBuilder` | Fluent builder and DSL entry-point (`CortexKernel.builder()` / `Kernel { }` DSL). |
| `ServiceRegistry` | Typed service locator. Resolves connectors and other infrastructure by type and optional id. |
| `KernelFactory` | Convenience factory (`createWithConnector`) for single-connector kernels. |

### `agents/`

| Type | Responsibility |
|------|----------------|
| `ChatCompletionAgent` | Stateful conversation loop. Maintains internal `ChatHistory`. Delegates inference to the `ChatCompletionConnector` resolved from `ServiceRegistry`. Drives the tool-call loop via `AutoFunctionCalling` when plugins are registered. |
| `AgentResponse` | Return value of `invoke`: final text, tool-call log, optional diagnostics. |
| `AgentInvokeOptions` | Per-call settings: `ExecutionSettings`, `maxToolIterations`. |
| `AgentStreamingChunk` (iOS) | Streaming return type for `invokeStreaming`. |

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
| `ChatHistory` | Ordered list of `ChatMessage`s. Mutated by `ChatCompletionAgent` across turns. |
| `ChatMessage` | Single message: role (`system` / `user` / `assistant` / `tool`) + text content. |
| `AuthorRole` | Enum of message roles. |

### `templates/`

| Type | Responsibility |
|------|----------------|
| `KernelPromptTemplate` | `{{variable}}` interpolation. `render(variables)` returns the final prompt string. `variables` property lists all declared placeholders. |
| `PromptVariable` | (Android) Metadata for a template variable. |

### `connectors/`

| Type | Responsibility |
|------|----------------|
| `ChatCompletionConnector` | Platform-neutral interface. `runCompletion` (blocking) and `runCompletionStreaming` (streaming). Implemented by `cortexkernel-core` binding layer. |
| `ExecutionSettings` | Inference parameters: `maxTokens`, `temperature`, `topP`, `tools`. |
| `InferenceResult` | Structured single-turn result: text or tool-call list, model id, usage, thinking content. |
| `StreamingChunk` | Single token chunk from a streaming completion: `textDelta`, `isFinal`, `modelId`. |
| `ToolCall` / `ToolDefinition` | Model-requested tool invocation and its schema definition. |

#### Cross-Platform Streaming Type Parity

| Concept | Android | iOS |
|---------|---------|-----|
| Connector-level chunk | `StreamingChunk` | `StreamingChunk` |
| Agent-level chunk | `StreamingChunk` | `AgentStreamingChunk` |
| Agent stream return type | `Flow<StreamingChunk>` | `AsyncThrowingStream<AgentStreamingChunk, Error>` |

`AgentStreamingChunk` (iOS) is a thin wrapper over `StreamingChunk` at the agent boundary.
Both types expose the same fields: `textDelta`, `isFinal`, `modelId`.

### `planning/`

| Type | Responsibility |
|------|----------------|
| `AutoFunctionCalling` | Drives the model ↔ tool dispatch loop. Calls `runCompletion` in a loop, dispatches tool calls via `PluginRegistry`, feeds results back as `tool` messages, and stops when the model returns a text response or the iteration cap is hit. |
| `AutoFunctionCallingResult` | Result of a completed tool loop: text, tool-call log, usage, iteration count. |
| `ToolCallRecord` | Single tool invocation record: `ToolCall` + result string. |
| `Planner` | Interface for future goal-decomposition planners (MVP+; not implemented). |

### `diagnostics/`

| Type | Responsibility |
|------|----------------|
| `AgentDiagnostics` | Runtime diagnostics attached to `AgentResponse`. Aggregates all sub-fields. |
| `TokenUsage` | Prompt tokens, completion tokens, total tokens. Supports accumulation via `+`. |
| `ExecutionTimings` | Total wall-clock ms and iteration count for an invocation. |
| `ModelMetadata` | Connector and model descriptor surfaced by the core layer. |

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
  │             │     YES → invoke each via PluginRegistry → add tool results to history → repeat
  │             │     NO  → return AutoFunctionCallingResult
  │     NO  → connector.runCompletion(history.messages, settings)
  │
  └── AgentResponse(text, toolCallLog, diagnostics)
```

---

## Data Flow — Streaming Invocation

```
agent.invokeStreaming("Tell me a story.")
  │
  ├── [returns Flow<StreamingChunk> (Kotlin) or AsyncThrowingStream (Swift)]
  │
  ├── connector.runCompletionStreaming(messages, settings)
  │       emits StreamingChunk(textDelta=…, isFinal=false) × N
  │       emits StreamingChunk(textDelta="", isFinal=true, modelId=…)
  │
  └── onCompletion: assembled text → history.addAssistantMessage(...)
```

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

The `:CortexKernel` module re-exports all three artifacts to consumers via `api`:

- `CortexKernelCore`
- `CortexKernelMemory`
- `CortexKernelAiLiteRtLm`

### iOS — SPM binary package

`Package.swift` declares three local SPM packages under `cortexkernel-core/platforms/ios/`,
each wrapping one xcframework:

```swift
.package(path: "../../../../cortexkernel-core/platforms/ios/CortexKernelCore")
.package(path: "../../../../cortexkernel-core/platforms/ios/CortexKernelMemory")
.package(path: "../../../../cortexkernel-core/platforms/ios/CortexKernelAiLiteRtLm")
```

The `CortexKernel` target links `CortexKernelCoreKit`, `CortexKernelMemoryKit`, and
`CortexKernelAiLiteRtLmKit`. Build xcframeworks first:

```bash
cd cortexkernel-core && make ios
```

---

## Key Design Principles

1. **Thin orchestration layer** — business logic lives in `cortexkernel-core`.
   `cortexkernel` glues components together and defines the developer-facing API.
2. **Platform parity** — Kotlin and Swift APIs mirror each other's shape so
   documentation and samples stay consistent across platforms.
3. **No blocking calls in async pipelines** — streaming inference uses `Flow`
   (Kotlin) and `AsyncThrowingStream` (Swift).
4. **Plugin isolation** — plugins are invoked through a narrow
   `KernelFunction → FunctionResult` boundary; they never hold kernel references.
5. **Backward compatibility** — deprecated aliases (`ChatMessageContent`) are kept
   until a major version bump to avoid breaking connector implementations.
