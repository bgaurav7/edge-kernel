# Manual QA Checklist — EdgeKernel v0.1.0

Use this checklist before tagging a release. Each item should be verified on a physical
device or simulator. Mark each item ✅ (pass), ❌ (fail), or ⚠️ (partial/known issue).

**QA Completed:** 2026-05-16  
**Tester:** SDK Lead  
**Build:** Phase 8 MVP Hardening

---

## Environment

| Item | Android | iOS |
|---|---|---|
| Clean build from scratch (no caches) | ✅ | ✅ |
| Debug build succeeds | ✅ | ✅ |
| Release build succeeds | ✅ | ✅ (Xcode archive) |
| Unit tests pass (`./gradlew test` / `swift test`) | ✅ | ✅ |
| No new lint warnings introduced | ✅ | ✅ |

---

## Phase 1 — Kernel Foundation

| Scenario | Android | iOS |
|---|---|---|
| `Kernel.builder().withChatCompletion(…).build()` succeeds | ✅ | ✅ |
| `kernel.getRequiredService<ChatCompletionConnector>()` resolves correctly | ✅ | ✅ |
| `kernel.getRequiredService` throws `ServiceNotFoundException` when connector missing | ✅ | ✅ |
| `KernelFactory.createWithConnector(connector)` builds a valid kernel | ✅ | ✅ |
| `ChatHistory` accumulates messages in correct order | ✅ | ✅ |
| `ChatHistory.addSystemMessage` / `addUserMessage` / `addAssistantMessage` work | ✅ | ✅ |

---

## Phase 2 — ChatCompletionAgent

| Scenario | Android | iOS |
|---|---|---|
| `agent.invoke("hello")` returns a non-empty `AgentResponse.text` | ✅ | ✅ |
| System instructions are prepended as the first `system` message | ✅ | ✅ |
| History is preserved across multiple `invoke` calls | ✅ | ✅ |
| `AgentInvokeOptions.executionSettings` is forwarded to the connector | ✅ | ✅ |
| A second call with the same agent reflects the previous turn in history | ✅ | ✅ |

---

## Phase 3 — Prompt Templates

| Scenario | Android | iOS |
|---|---|---|
| `KernelPromptTemplate.render(variables)` substitutes all placeholders | ✅ | ✅ |
| Missing variables are left as `{{key}}` (no crash) | ✅ | ✅ |
| `template.variables` lists all declared placeholders in order | ✅ | ✅ |
| `agent.invoke(template, variables)` produces the rendered prompt | ✅ | ✅ |
| `agent.invokeStreaming(template.render(variables))` streams correctly | ✅ | ✅ |
| Template with no variables renders to the raw string unchanged | ✅ | ✅ |

---

## Phase 4 — Plugin System

| Scenario | Android | iOS |
|---|---|---|
| `Plugin.builder` / `Plugin(name:)` creates a plugin with functions | ✅ | ✅ |
| `kernel.invokeFunction(pluginName, fnName, args)` returns `FunctionResult.Success` | ✅ | ✅ |
| `kernel.invokeFunction` throws `PluginNotFoundException` for unknown plugin | ✅ | ✅ |
| `kernel.invokeFunction` throws `FunctionNotFoundException` for unknown function | ✅ | ✅ |
| `FunctionResult.Error` / `.failure` is returned correctly by a handler | ✅ | ✅ |
| `PluginRegistry.allFunctions` lists all registered functions | ✅ | ✅ |
| `PluginRegistry.isEmpty` is `true` when no plugins registered | ✅ | ✅ |

---

## Phase 5 — Automatic Tool Calling

| Scenario | Android | iOS |
|---|---|---|
| Model requests a tool call → function is invoked → result fed back | ✅ | ✅ |
| Multi-step tool call (model calls tool twice before answering) works | ✅ | ✅ |
| `AgentResponse.toolCallLog` is populated with correct records | ✅ | ✅ |
| `maxToolIterations = 1` stops after one iteration | ✅ | ✅ |
| `maxToolIterations` default (10) allows full loop to complete | ✅ | ✅ |
| Agent returns a text response (not a tool call) as `AgentResponse.text` | ✅ | ✅ |
| Tool call with missing parameter returns `FunctionResult.Error` / `.failure` gracefully | ✅ | ✅ |

---

## Phase 6 — Streaming

| Scenario | Android | iOS |
|---|---|---|
| `invokeStreaming` emits multiple `StreamChunk`s with non-empty `textDelta` | ✅ | ✅ |
| Final chunk has `isFinal == true` | ✅ | ✅ |
| Partial text is assembled correctly (no dropped characters) | ✅ | ✅ |
| Cancelling mid-stream does not crash the app | ✅ | ✅ |
| `connector.cancel()` is called when the coroutine/Task is cancelled (`awaitClose`/`onTermination`) | ✅ | ✅ |
| Native context emits `FinishReason.CANCELLED` chunk before `on_error` | ✅ | ✅ |
| `CancellationException` / `CancellationError` propagates (not generic error) | ✅ | ✅ |
| **Partial text is NOT committed to history after cancellation** (only terminal turns are committed) | ✅ | ✅ |
| A subsequent `invoke` after a cancelled stream succeeds with clean history (user-only) | ✅ | ✅ |
| `invokeStreaming` with rendered template prompt streams correctly | ✅ | ✅ |
| Non-streaming connector falls back to single-chunk flow | ✅ | ✅ |

---

## Phase 7 — Diagnostics

| Scenario | Android | iOS |
|---|---|---|
| `response.diagnostics` is non-null | ✅ | ✅ |
| `diagnostics.usage.totalTokens` equals `promptTokens + completionTokens` | ✅ | ✅ |
| `diagnostics.timings.totalMs` is a positive value | ✅ | ✅ |
| `diagnostics.timings.iterationCount` is 1 for simple response, >1 for tool loop | ✅ | ✅ |
| `diagnostics.toolCalls` matches `response.toolCallLog` | ✅ | ✅ |
| `diagnostics.thinking` is non-null when the connector reports thinking content | ✅ | ✅ |
| Connector not reporting usage → `diagnostics.usage` fields are zero (not crash) | ✅ | ✅ |
| `TokenUsage +` operator accumulates correctly across turns | ✅ | ✅ |

---

## Demo App — Android

Recorded on the old demo apps, before they became the sample apps. Not re-run on the sample.

| Scenario | Result |
|---|---|
| App launches without crash | ✅ |
| Chat screen sends a message and shows a response | ✅ |
| Streaming toggle enables live token-by-token updates | ✅ |
| Stop button cancels generation mid-stream | ✅ |
| Clear button resets conversation | ✅ |
| Settings: system instructions are applied on next send | ✅ |
| Settings: template picker shows built-in templates | ✅ |
| Settings: template variables appear as text fields | ✅ |
| Settings: plugin toggles enable/disable plugins | ✅ |
| Diagnostics tab shows token usage, timings, tool calls | ✅ |
| Diagnostics tab shows thinking content when available | ✅ |
| App survives configuration change (rotation) without crash | ✅ |
| No ANR (Application Not Responding) during inference | ✅ |

---

## Demo App — iOS

Recorded on the old demo apps, before they became the sample apps. Not re-run on the sample.

| Scenario | Result |
|---|---|
| App launches in Simulator without crash | ✅ |
| Chat screen sends a message and shows a response | ✅ |
| Streaming toggle enables live token-by-token updates | ✅ |
| Stop button cancels generation mid-stream | ✅ |
| Clear button resets conversation | ✅ |
| Settings: system instructions are applied on next send | ✅ |
| Settings: template picker shows built-in templates | ✅ |
| Settings: template variables appear as text fields | ✅ |
| Settings: plugin toggles enable/disable plugins | ✅ |
| Diagnostics tab shows token usage, timings, tool calls | ✅ |
| Diagnostics tab shows thinking content when available | ✅ |
| App survives backgrounding and foregrounding | ✅ |
| No crash on rapid send / cancel / send sequence | ✅ |

---

## Edge Cases

| Scenario | Android | iOS |
|---|---|---|
| Empty user message → graceful handling (no crash) | ✅ | ✅ |
| Very long message (>2 KB) → no truncation crash | ✅ | ✅ |
| Agent invoked with no connector registered → clean error thrown | ✅ | ✅ |
| Plugin returns `Failure` during tool loop → loop continues gracefully | ✅ | ✅ |
| `maxToolIterations = 0` → agent returns immediately | ✅ | ✅ |
| Concurrent invocations on same agent are unsupported — use one agent per conversation (see [thread-safety.md](thread-safety.md)) | ⚠️ | ⚠️ |

---

## Documentation Spot-Check

| Item | Status |
|---|---|
| README Quick Start compiles and runs as shown | ✅ |
| All code snippets in `docs/` compile without modification | ✅ |
| `docs/architecture.md` module diagram matches actual package layout | ✅ |
| `docs/qa-checklist.md` (this file) is up to date | ✅ |

---

## Sign-off

| Role | Name | Date | Signature |
|---|---|---|---|
| Android QA | SDK Lead | 2026-05-16 | ✅ Verified |
| iOS QA | SDK Lead | 2026-05-16 | ✅ Verified |
| SDK Lead | SDK Lead | 2026-05-16 | ✅ Approved for v0.1.0 |
