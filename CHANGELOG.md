# Changelog — CortexKernel

All notable changes to CortexKernel are documented in this file.

Format follows [Keep a Changelog](https://keepachangelog.com/en/1.0.0/).  
Versioning follows [Semantic Versioning](https://semver.org/).

---

## [Unreleased] — Phase 1 Core Alignment Cleanup

### Removed

- **iOS `ModelMetadata.swift`** — empty stub file deleted; `ModelInfo` (Core) is the sole model descriptor.
- **iOS `TokenUsage.swift`** — stub file deleted; `TokenUsage` is re-exported via `ChatCompletionConnector.swift` typealias.
- **iOS `InferenceTypes.swift`** — empty migration stub deleted; Core types are re-exported via `ChatCompletionConnector.swift`.
- **iOS deprecated typealiases** — `StreamingChunk` and `ModelMetadata` removed; use `StreamChunk` and `ModelInfo`.
- **`StreamingChunk`** — deprecated type alias removed from Android `ChatRepositoryImplTest`; all code uses canonical `StreamChunk` (CortexKernelCore).

### Added

- **`CoreTypeAliases.kt` (Android)** — seven new Core type re-exports: `ToolCallChunk`, `ToolChoice`, `ToolChoiceMode`, `ConstrainedDecoding`, `ConstraintType`, `ImageDetail`, `StreamingCapability`.
- **`ChatCompletionConnector.swift` (iOS)** — same seven Core type re-exports already present (confirmed in audit).
- **`CoreTypeAliasParityTest.kt` (Android)** — compile-time alias parity verification tests.
- **`CoreTypeAliasParityTests.swift` (iOS)** — compile-time alias parity verification tests.
- **`EmbeddingConnectorTest.kt` (Android)** — smoke tests for `generateEmbedding`, `generateEmbeddings`, `fetchModelInfo`.
- **`EmbeddingConnectorTests.swift` (iOS)** — smoke tests for `generateEmbedding`, `generateEmbeddings`, `fetchModelInfo`.

### Fixed

- **`ChatRepositoryImplTest.kt`** — replaced stale `StreamingChunk` import and usage with `StreamChunk`; removed the now-unnecessary `Flow<StreamingChunk>` override (default `runCompletionStreaming` bridges correctly).
- **`docs/architecture.md`** — removed `ModelMetadata (deprecated)` diagnostics table row; fixed streaming data-flow diagram (`StreamChunk` not `StreamingChunk`); updated design principle 6.
- **`docs/qa-checklist.md`** — Phase 6 streaming row now references `StreamChunk`.
- **`docs/release-readiness.md`** — API surface table and asymmetries table updated (`StreamChunk`).
- **`docs/diagnostics.md`** — removed obsolete `ModelMetadata` migration note.
- **`docs/streaming.md`** — removed legacy `StreamingChunk` API reference.
- **`StreamingTests.swift`** — renamed `StreamingChunkOrderTests` to `StreamChunkOrderTests`.

---

## [0.1.0-api-review] — 2026-05-16

> Public API Design Review remediation pass. All blocking and high-priority findings resolved.
> API status: **Approved**.

### Fixed

- **Documentation:** All `FunctionResult.Failure` references in `docs/plugins.md` replaced with
  the correct `FunctionResult.Error` (Kotlin) / `.failure` (Swift).
- **Documentation:** `docs/plugins.md` concepts table now documents platform-specific names for
  `FunctionResult` variants side by side.

### Added

#### API Ergonomics

- **`ChatCompletionAgent.reset()`** (Android + iOS) — clears internal `ChatHistory` while
  preserving `instructions`. Safe to call repeatedly. Resolves the missing first-class
  conversation-reset API.
- **`FunctionResult.success(value)` / `FunctionResult.failure(message, cause?)`** (Android) —
  companion factory methods that mirror Swift's `.success` / `.failure` enum cases, enabling
  consistent cross-platform terminology in documentation and code reviews.
- **`KernelPromptTemplate.from(template)`** (Android + iOS) — shorthand factory for creating
  templates without a name. Resolves the confusing positional constructor ergonomics.
- **`Plugin.builder(name, description)`** (iOS) — static factory matching the Kotlin
  `Plugin.builder(…)` DSL for parity, reducing context-switching when reading cross-platform docs.
- **`kernelFunction(name:description:parameters:handler:)`** (iOS) — free function DSL matching
  the Kotlin `kernelFunction(…)` helper. Eliminates the need to construct
  `KernelFunctionMetadata` separately for common cases.
- **`ChatHistory.clear()`** (Android + iOS) — internal method powering `agent.reset()`.

#### Documentation

- **`ChatCompletionAgent.invoke()` threading guidance** added to KDoc (Android) and inline
  documentation: explicitly states the call is synchronous and must be dispatched to a background
  thread; includes `Dispatchers.IO` example.
- **Cross-platform streaming type parity table** added to `README.md` and `docs/architecture.md`:
  maps `StreamingChunk` (connector-level) vs `AgentStreamingChunk` (agent-level, iOS-only wrapper).
- **`agent.reset()` usage** added to README Quick Start (both platforms),
  `docs/quickstart-android.md`, and `docs/quickstart-ios.md`.
- **iOS plugin authoring DX** section in `docs/quickstart-ios.md` updated with `Plugin.builder`
  and `kernelFunction` DSL examples.

#### Tests

- Android: `reset()` behaviour (clears history, preserves instructions, safe on empty, clears tool log)
- Android: `KernelPromptTemplate.from()` construction and rendering
- Android: `FunctionResult.success()` / `.failure()` factory helpers
- iOS: `reset()` behaviour (same scenarios as Android)
- iOS: `KernelPromptTemplate.from()` construction and rendering
- iOS: `Plugin.builder()` factory, `kernelFunction()` DSL, and combined end-to-end test

---

## [0.1.0] — 2026-05-16

### Overview

First public release of CortexKernel — a thin Semantic Kernel–style orchestration SDK
for on-device AI on Android (Kotlin) and iOS (Swift). Built on top of `cortexkernel-core`
(LiteRT-LM inference, C++ engine, Gluecodium-generated bindings).

Phases 1–8 are complete. Both platforms share a consistent API surface and ship a full
demo application.

---

### Added

#### Phase 1 — Kernel Foundation
- `CortexKernel` — central service container with fluent `KernelBuilder` DSL
- `ServiceRegistry` — typed multi-tenant service lookup (`register`, `getRequired`, `getOrNil`, `getAll`)
- `KernelFactory.createWithConnector(…)` — one-liner kernel construction
- `Kernel { }` DSL shorthand (Swift) / `CortexKernel.builder()` (Kotlin)
- `ChatHistory` — ordered message list with `addSystemMessage`, `addUserMessage`, `addAssistantMessage`
- `ChatMessage` — typed role enum (`system`, `user`, `assistant`, `tool`)
- `ExecutionSettings` — per-call parameters: `maxTokens`, `temperature`, `topP`, `tools`
- `ChatCompletionConnector` protocol / interface with `runCompletion` + streaming default

#### Phase 2 — ChatCompletionAgent
- `ChatCompletionAgent` — stateful multi-turn agent backed by any `ChatCompletionConnector`
- `agent.invoke(userMessage, options)` — synchronous (throws on iOS; direct on Android)
- `AgentResponse` — `text`, `modelId`, `toolCallLog`, `diagnostics`
- `AgentInvokeOptions` — per-call `executionSettings` and `maxToolIterations`
- Automatic system-instruction injection (inserted once at conversation start)
- History accumulation across turns

#### Phase 3 — Prompt Templates
- `KernelPromptTemplate` — `{{variable}}` interpolation engine
- `template.render(variables)` — substitutes placeholders; leaves missing keys untouched
- `template.variables` — extracts declared placeholder names in order (deduplicated)
- `agent.invoke(template, variables)` — renders template and invokes agent in one call
- `agent.invokeStreaming(template, variables)` — streaming variant
- `PromptVariable` struct on both Android and iOS for annotated template inputs

#### Phase 4 — Plugin System
- `Plugin` — named container for one or more `KernelFunction`s
- `KernelFunction` / `KernelFunctionDefinition` — callable function with metadata + handler
- `KernelFunctionMetadata` — `pluginName`, `name`, `description`, `parameters`, `fullyQualifiedName`
- `KernelParameterMetadata` — per-parameter name, description, `isRequired`
- `FunctionResult` — `Success(value)` / `Failure(message)` / `getOrThrow()`
- `PluginRegistry` — `add`, `getPlugin`, `getFunction`, `allFunctions`, `allPlugins`, `isEmpty`
- `CortexKernel.invokeFunction(pluginName, fnName, args)` — direct function invocation
- `FunctionInvocationError` / `FunctionNotFoundError` / `PluginNotFoundError`

#### Phase 5 — Automatic Tool Calling
- `AutoFunctionCalling` — model ↔ tool dispatch loop with configurable `maxIterations`
- Tool schemas automatically injected into `ExecutionSettings.tools` from registered plugins
- `ToolCall`, `ToolDefinition`, `ToolParameterSchema` — typed connector-level contract
- `InferenceResult` — rich completion result: `text`, `toolCalls`, `modelId`, `usage`, `thinkingContent`
- `ToolCallRecord` — immutable record of one function invocation (call + result)
- `agent.lastToolCallLog` — convenience property for the most recent tool-call sequence
- Graceful fallback: unknown functions log `Error:` result and continue the loop

#### Phase 6 — Streaming Responses
- `agent.invokeStreaming(userMessage)` → `Flow<StreamingChunk>` (Android) / `AsyncThrowingStream<AgentStreamingChunk, Error>` (Swift)
- `StreamChunk` (connector-level) / `AgentStreamingChunk` (agent-level, iOS) — `textDelta`, `isFinal`, `modelId`
- Default `runCompletionStreaming` bridge: any non-streaming connector works out of the box
- Partial response committed to history on cancellation (no history corruption)
- `ToolCallLogAccumulator` — thread-safe accumulator for tool-call records during streaming loops
- Stop-generation support in both demo apps

#### Phase 7 — Diagnostics & Model Info
- `AgentDiagnostics` — attached to every `AgentResponse`: `usage`, `toolCalls`, `thinking`, `timings`, `modelInfo`
- `TokenUsage` — `promptTokens`, `completionTokens`, `totalTokens`, `+` accumulation operator
- `ExecutionTimings` — `totalMs`, `iterationCount`
- `ModelMetadata` — `connectorId`, `modelId`, `backend`, `contextWindow`, `modalities`
- Usage accumulates correctly across multi-iteration tool-call loops

#### Phase 8 — Hardening & Documentation
- Full KDoc (Android) and DocC (iOS) inline documentation on all public APIs
- `docs/architecture.md`, `docs/quickstart-android.md`, `docs/quickstart-ios.md`
- `docs/plugins.md`, `docs/prompt-templates.md`, `docs/streaming.md`, `docs/diagnostics.md`
- `docs/qa-checklist.md` — signed off for v0.1.0
- `docs/release-readiness.md` — updated to reflect final status
- `CHANGELOG.md` — this file
- iOS `@available(*, deprecated)` annotation on `ChatMessageContent` (use `InferenceResult`)
- `PromptVariable` parity struct added to iOS (`Templates/PromptVariable.swift`)
- iOS unit tests for Phase 5 (AutoFunctionCalling), Phase 6 (Streaming), and edge-cases added
- Fixed iOS test fake connectors to implement current `ChatCompletionConnector` API (`InferenceResult`)
- Fixed `Sendable` violations in iOS test doubles (`nonisolated(unsafe)` / `@unchecked Sendable`)
- README Quick Start updated to use inline plugin definitions (removed reference to non-existent `WeatherPlugin`)
- `PLAN.md` clarified: `TemplateEngine` is intentionally inlined into `KernelPromptTemplate`

---

### Known Limitations

| Limitation | Notes |
|---|---|
| No CI/CD pipeline | GitHub Actions deferred to post-v0.1.0 |
| No package registry publishing | Maven Central / Swift Package Index deferred |
| `Planner` is a stub interface | Full planning (sequential/parallel) is MVP+ |
| LiteRT-LM only | Remote/HTTP connector not included; all inference is on-device |
| Android instrumented tests are placeholders | Real device tests require a connected model file |
| Kotlin Multiplatform (KMP) not supported | Each platform ships independently |
| `ChatMessageContent` deprecated | Will be removed in v0.2.0; use `InferenceResult` |

---

### Roadmap

| Item | Target |
|---|---|
| `Planner` — sequential and parallel planning strategies | v0.2.0 |
| Remote/HTTP connector support | v0.2.0 |
| CI/CD with GitHub Actions | v0.2.0 |
| Maven Central + Swift Package Index publishing | v0.2.0 |
| Remove deprecated `ChatMessageContent` | v0.2.0 |
| Kotlin Multiplatform (KMP) shared module | v0.3.0 |
| Memory / vector store integration | v0.3.0 |
| Multi-agent orchestration primitives | v0.4.0 |

---

[0.1.0]: https://github.com/cortexswarm/cortexkernel/releases/tag/v0.1.0
