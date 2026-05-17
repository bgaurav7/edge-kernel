# CortexKernel MVP — Revised Phase-by-Phase Development Plan (DX-First)

This plan is optimized for developer experience (DX) and uses a **single unified Chat App** on Android and iOS as the primary sample application.

Each phase incrementally adds capabilities to the same app rather than creating separate demo screens.

The result is that every phase is:

* Fully usable
* Fully testable
* Visible in UI
* Demonstrable to developers
* Incrementally releasable

This aligns with the CortexKernel architecture, where the Kotlin/Swift kernel layer is a lightweight orchestration layer on top of `cortexkernel-core`. 

---

# MVP Goal

By the end of MVP, developers can write:

```kotlin
val weatherPlugin = Plugin.builder("Weather", "Provides weather data")
    .addFunction(kernelFunction(name = "getForecast") { args ->
        FunctionResult.Success("Sunny, 30°C in ${args["city"]}")
    })
    .build()

val kernel = CortexKernel.builder()
    .withChatCompletion(connector)
    .withPlugin(weatherPlugin)
    .build()

val agent = ChatCompletionAgent(
    kernel = kernel,
    instructions = "You are a helpful assistant."
)

val response = agent.invoke("Will it rain in Mumbai today?")
println(response.text)
```

And the same conceptual API exists in Swift.

> **Note:** `TemplateEngine` is intentionally inlined into `KernelPromptTemplate` — there is no separate `TemplateEngine` class. This keeps the template API minimal and self-contained. A standalone `TemplateEngine` interface may be introduced in a future release if template compilation or caching is required.

---

# Unified Sample App Vision

One Chat App with:

### Main Chat Screen

* Conversation transcript
* Input field
* Send / Stop / Clear

### Settings Panel

* System instructions
* Prompt template selection
* Plugin toggles
* Streaming toggle
* Temperature / max tokens
* Thinking toggle

### Diagnostics Panel

* Tool calls
* Token usage
* Metadata
* Thinking content
* Model info

Each phase adds capabilities to this same app.

---

# Phase 1 — Kernel Foundation + Basic Chat

## Goal

Implement the kernel container and direct chat through a registered connector.

## Implement

### `kernel`

* `CortexKernel`
* `KernelBuilder`
* `KernelFactory`
* `ServiceRegistry`

### `history`

* `ChatHistory`

### `connectors`

* Convenience helpers if needed

## Public API

```kotlin
val kernel = CortexKernel.builder()
    .withChatCompletion(connector)
    .build()
```

## Sample App Features

* Chat transcript
* Input field
* Send button
* Clear button
* Model info section

## Tests

* Service registration
* Required service lookup
* ChatHistory operations

## Definition of Done

Users can send prompts and receive responses.

---

# Phase 2 — ChatCompletionAgent

## Goal

Introduce the main high-level abstraction.

## Implement

### `agents`

* `ChatCompletionAgent`
* `AgentResponse`
* `AgentInvokeOptions`

## Capabilities

* Internal history
* System instructions
* Stateless developer API

## Sample App Features

* Instructions editor
* “Use Agent” mode (default)

## Tests

* Instructions inserted as system message
* History preserved across turns

## Definition of Done

Developers can chat via `ChatCompletionAgent`.

---

# Phase 3 — Prompt Templates

## Goal

Support reusable prompts and parameter substitution.

## Implement

### `templates`

* `KernelPromptTemplate`
* `TemplateEngine`
* `PromptVariable`

## Sample App Features

* Template picker
* Variable editor

## Tests

* Variable substitution
* Missing variable behavior

## Definition of Done

Users can select templates before sending prompts.

---

# Phase 4 — Plugin System

## Goal

Register native functions.

## Implement

### `plugins`

* `Plugin`
* `KernelFunction`
* `PluginRegistry`
* `FunctionResult`

## Sample App Features

* Plugin list
* Enable/disable toggles
* Manual function invocation (optional)

## Tests

* Registration
* Lookup
* Invocation

## Definition of Done

Plugins are discoverable and callable.

---

# Phase 5 — Automatic Tool Calling

## Goal

Run end-to-end tool loops.

## Implement

### `planning`

* `AutoFunctionCalling`

LiteRT-LM already renders tool definitions and returns structured tool calls. 

## Sample App Features

* Tool call timeline
* Final assistant answer
* Plugin toggles

## Tests

* Single tool call
* Multi-step calls
* Iteration limits

## Definition of Done

Tool calling works automatically.

---

# Phase 6 — Streaming Responses

## Goal

Support token-by-token updates.

## Implement

* `invokeStreaming()`
* Streaming state models

## Sample App Features

* Streaming toggle
* Live transcript updates
* Stop generation button

## Tests

* Ordered chunks
* Final assembly

## Definition of Done

Streaming works end-to-end.

---

# Phase 7 — Diagnostics & Model Info

## Goal

Expose runtime introspection for developers.

## Implement

* Metadata adapters
* Diagnostic models

## Sample App Features

* Usage statistics
* Tool calls
* Thinking content
* Connector/model info

## Tests

* Metadata extraction
* Diagnostic formatting

## Definition of Done

Developers can inspect model behavior.

---

# Phase 8 — MVP Hardening & Release

## Goal

Prepare `v0.1.0`.

## Tasks

### Documentation

* README quick start
* Plugin tutorial
* Chat examples

### Testing

* Android and iOS test suites

### CI

* Build and test workflows

### Release

* Versioning
* Changelog
* Git tag

## Definition of Done

MVP is releasable.

---

# Unified Chat App Capability Matrix

| Phase | New Capability         |
| ----- | ---------------------- |
| 1     | Basic chat             |
| 2     | Agent abstraction      |
| 3     | Prompt templates       |
| 4     | Plugin registration    |
| 5     | Automatic tool calling |
| 6     | Streaming              |
| 7     | Diagnostics            |
| 8     | Release readiness      |

---

# Recommended Package Progression

| Phase | Packages Added          |
| ----- | ----------------------- |
| 1     | `kernel`, `history`     |
| 2     | `agents`                |
| 3     | `templates`             |
| 4     | `plugins`               |
| 5     | `planning`              |
| 6     | `agents` streaming APIs |
| 7     | Diagnostics models      |
| 8     | Documentation and CI    |

---

# Final MVP Deliverables

## Core APIs

* `CortexKernel`
* `KernelBuilder`
* `ChatCompletionAgent`
* `KernelPromptTemplate`
* `Plugin`
* `KernelFunction`
* `AutoFunctionCalling`

## Unified Sample App

* Chat UI
* Settings panel
* Diagnostics panel

## Documentation

* Quick start
* Tutorials
* Architecture overview

---

# MVP Success Criteria

A native Android or iOS developer can:

1. Add the SDK.
2. Create a kernel.
3. Register a connector.
4. Register plugins.
5. Create a `ChatCompletionAgent`.
6. Chat with the model.
7. Use prompt templates.
8. Execute tool calls automatically.
9. Enable streaming.
10. Inspect diagnostics.

---

# Bottom Line

> **Build CortexKernel in 8 incremental phases, each enhancing a single unified Chat App and improving the developer experience until the SDK reaches a polished Semantic Kernel–style MVP for native Android and iOS developers.**
