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

### Android — AAR via `mavenLocal()`

`cortexkernel-core` publishes three AARs under the Maven group
`com.cortexswarm.cortexkernel`. Publish them to the local Maven cache once, then
Gradle resolves them like any remote dependency:

```bash
cd cortexkernel-core/platforms/android
./gradlew publishToMavenLocal
```

`settings.gradle.kts` lists `mavenLocal()` first in `dependencyResolutionManagement`
so the locally published AARs take precedence over any remote coordinates:

```kotlin
repositories {
    mavenLocal()   // resolves cortexkernel-core AARs
    google()
    mavenCentral()
}
```

The `:CortexKernel` module exposes all three artifacts to consumers via `api`:

- `CortexKernelCore`
- `CortexKernelMemory`
- `CortexKernelAiLiteRtLm` (LiteRT-LM connector)

### iOS — SPM binary package

`Package.swift` depends on three local SPM packages under `cortexkernel-core/platforms/ios/`,
each wrapping one xcframework:

```swift
.package(path: "../../../../cortexkernel-core/platforms/ios/CortexKernelCore")
.package(path: "../../../../cortexkernel-core/platforms/ios/CortexKernelMemory")
.package(path: "../../../../cortexkernel-core/platforms/ios/CortexKernelAiLiteRtLm")
```

The `CortexKernel` target links `CortexKernelCoreKit`, `CortexKernelMemoryKit`, and
`CortexKernelAiLiteRtLmKit` from those packages.

Build the xcframeworks first, then SPM resolves them automatically on `swift build`
or when Xcode resolves packages:

```bash
cd cortexkernel-core && make ios
```

## Key Design Principles

1. **Thin orchestration layer** — business logic lives in `cortexkernel-core`.
   `cortexkernel` only glues components together and defines the developer-facing API.
2. **Platform parity** — Kotlin and Swift APIs mirror each other's shape so
   documentation and samples stay consistent across platforms.
3. **No blocking calls in async pipelines** — streaming inference uses `Flow`
   (Kotlin) and `AsyncThrowingStream` (Swift).
4. **Plugin isolation** — plugins are invoked through a narrow
   `KernelFunction → result` boundary; they never hold kernel references directly.
