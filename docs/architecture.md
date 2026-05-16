# CortexKernel Architecture

## Overview

`cortexkernel` is the public orchestration SDK. All heavy computation (model
inference, tokenization, memory management) runs inside `cortexkernel-core` — a
C++ library accessed through Gluecodium-generated Kotlin and Swift bindings.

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
│       └── AutoFunctionCalling                            │
│                                                           │
│  KernelPromptTemplate                                     │
└────────────────────────┬─────────────────────────────────┘
                         │ api(cortexkernel-core)
┌────────────────────────▼─────────────────────────────────┐
│                  cortexkernel-core                        │
│                                                           │
│  LimeIDL → Gluecodium → Kotlin/Swift bindings            │
│  C++ engine: LiteRT-LM inference, memory, tokenizer      │
│                                                           │
│  Android: AAR (CortexKernelCore, Memory, AiLiteRtLm)    │
│  iOS:     XCFrameworks (same modules)                    │
└──────────────────────────────────────────────────────────┘
```

## Module Responsibilities

### `kernel/`
- `CortexKernel` — execution context; owns plugin + service registries.
- `KernelBuilder` — fluent builder / DSL entry-point.
- `ServiceRegistry` — typed service locator for connectors and infrastructure.

### `agents/`
- `ChatCompletionAgent` — stateful conversation loop; delegates inference to the
  connector resolved from `ServiceRegistry`.

### `plugins/`
- `@KernelPlugin` / `KernelPlugin` protocol — marks a class as a plugin.
- `@KernelFunction` / `KernelFunctionMetadata` — marks/describes an invokable tool.
- `PluginRegistry` — indexes plugins + functions by name.
- `AutoFunctionCalling` — drives the model ↔ tool dispatch loop.

### `history/`
- `ChatHistory` + `ChatMessage` + `AuthorRole` — conversation state.

### `templates/`
- `KernelPromptTemplate` — `{{variable}}` interpolation for prompt strings.

### `connectors/`
- `ChatCompletionConnector` interface — platform-neutral contract; implemented by
  the `cortexkernel-core` binding layer.

### `planning/` *(MVP+)*
- `Planner` interface — goal decomposition into sequential function-call plans.

## Dependency Wiring

### Android
The Gradle composite build in `settings.gradle.kts` substitutes Maven coordinates
for `cortexkernel-core` with local project dependencies during development:

```kotlin
includeBuild("../../../cortexkernel-core/platforms/android") {
    dependencySubstitution {
        substitute(module("com.cortexswarm.cortexkernel:CortexKernelCore"))
            .using(project(":CortexKernelCore"))
        // ...
    }
}
```

### iOS
`Package.swift` references the local `cortexkernel-core/platforms/ios` package
(which wraps pre-built xcframeworks as binary targets). Uncomment the `.package(path:)`
entry after running `make ios` in `cortexkernel-core`.

## Key Design Principles

1. **Thin orchestration layer** — business logic lives in `cortexkernel-core`.
   `cortexkernel` only glues components together and defines the developer-facing API.
2. **Platform parity** — Kotlin and Swift APIs mirror each other's shape so
   documentation and samples stay consistent across platforms.
3. **No blocking calls in async pipelines** — streaming inference uses `Flow`
   (Kotlin) and `AsyncThrowingStream` (Swift).
4. **Plugin isolation** — plugins are invoked through a narrow
   `KernelFunction → result` boundary; they never hold kernel references directly.
