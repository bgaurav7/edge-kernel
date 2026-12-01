# CortexKernel

> Thin Semantic Kernel–style orchestration SDK for on-device AI — Kotlin (Android) and Swift (iOS).

`CortexKernel` is a lightweight orchestration SDK on top of [`cortexkernel-core`](../cortexkernel-core/README.md).
The SDK depends only on **CortexKernelCore** (canonical types and contracts). Optional runtime modules
such as **CortexKernelAiLiteRtLm** are composed by your app or the included demo apps — not bundled
into the public SDK.

---

## Key Features

| Feature | Description |
|---|---|
| **Kernel + Builder** | Fluent builder / DSL to wire connectors and plugins |
| **ChatCompletionAgent** | Stateful multi-turn chat with automatic history management |
| **Multimodal Support** | Image and Audio inputs via `ChatHistory` |
| **Advanced Inference** | Structured JSON output and explicit Tool Choice control |
| **Prompt Templates** | `{{variable}}` interpolation for reusable prompts |
| **Plugin System** | Register native functions the model can call |
| **Automatic Tool Calling** | Full model ↔ tool dispatch loop with configurable iteration cap |
| **Streaming Responses** | Token-by-token updates via `Flow` or `AsyncThrowingStream` |
| **Capability Aware** | Adaptive behavior based on reported model features |
| **Platform Parity** | Kotlin and Swift APIs with high feature parity |

---

## Documentation

- [`docs/quickstart-android.md`](docs/quickstart-android.md) — Get started on Android
- [`docs/quickstart-ios.md`](docs/quickstart-ios.md) — Get started on iOS
- [`docs/multimodal.md`](docs/multimodal.md) — Vision and Audio support
- [`docs/structured-output.md`](docs/structured-output.md) — JSON Mode and Schema constraints
- [`docs/capability-checks.md`](docs/capability-checks.md) — Model feature detection
- [`docs/streaming.md`](docs/streaming.md) — UI integration and stop support
- [`docs/plugins.md`](docs/plugins.md) — Tool calling and function orchestration
- [`docs/diagnostics.md`](docs/diagnostics.md) — Performance and usage telemetry
- [`docs/architecture.md`](docs/architecture.md) — In-depth architectural details

---

## Installation

### Android — Gradle

`CortexKernel` is distributed as a module inside this repository. Add the `:CortexKernel`
module to your project (or publish to Maven Local from `cortexkernel-core` first).

```kotlin
// app/build.gradle.kts
dependencies {
    implementation(project(":CortexKernel"))  // api-transitive: CortexKernelCore only
}
```

For on-device LiteRT-LM inference, add the optional AAR and register connectors from
`LiteRtLmConnectorFactory` (see [`docs/quickstart-android.md`](docs/quickstart-android.md) and the demo under `platforms/android/app`).

> Requires **Android API 28+** and a **64-bit device**.

### iOS — Swift Package Manager

```swift
// Package.swift
.package(path: "path/to/cortexkernel/platforms/ios/CortexKernel")
```

Link native layers via `CortexKernelCoreKit` / `CortexKernelAiLiteRtLmKit` from
`cortexkernel-core` (see [`docs/quickstart-ios.md`](docs/quickstart-ios.md) for link vs
`import` rules).

> Requires **iOS 17+** and **Swift 6**.

---

## Quick Start

### Android (Kotlin)

```kotlin
// 1. Build the kernel (connector from LiteRtLmConnectorFactory or your own Core implementation)
val kernel = CortexKernel.builder()
    .withChatCompletion(connector)
    .withEmbeddings(embeddingConnector) // optional
    .withPlugin(weatherPlugin)
    .build()

// 2. Create the agent
val agent = ChatCompletionAgent(kernel, instructions = "You are a helpful assistant.")

// 3. Multimodal: Add an image
agent.history.addUserImage(imageBytes, "image/jpeg")

// 4. Chat
val response = agent.invoke("What's in this image?")
println(response.text)
```

### iOS (Swift)

```swift
// 1. Build the kernel
let kernel = CortexKernel.builder()
    .withChatCompletion(connector)
    .withEmbeddings(embeddingConnector)
    .withPlugin(weatherPlugin)
    .build()

// 2. Create the agent
let agent = ChatCompletionAgent(kernel: kernel, instructions: "You are a helpful assistant.")

// 3. Advanced: request JSON output (synchronous invoke — run off the main actor)
let response = try agent.invokeJson("Generate a user profile")
print(response.text)
```

---

## Documentation

- [Embeddings](docs/embeddings.md)
- [Streaming](docs/streaming.md)
- [Plugins](docs/plugins.md)
- [Multimodal](docs/multimodal.md)
- [Structured output](docs/structured-output.md)
- [Capability checks](docs/capability-checks.md)

---

## Running Tests

```bash
# All platforms
make test

# Android only (from platforms/android/)
cd platforms/android && ./gradlew :CortexKernel:testDebugUnitTest

# iOS only
scripts/test-ios.sh
```

---

## Architecture Overview

```
┌──────────────────────────────────────────────────────────┐
│                     Your Application                     │
└────────────────────────┬─────────────────────────────────┘
                         │ imports
┌────────────────────────▼─────────────────────────────────┐
│                    CortexKernel SDK                       │
│                                                           │
│  KernelBuilder → CortexKernel                            │
│       ├── PluginRegistry  ←→ KernelFunction              │
│       ├── ServiceRegistry ←→ Connectors                  │
│       └── ChatHistory (Multimodal)                        │
│                                                           │
│  ChatCompletionAgent                                      │
│       └── AutoFunctionCalling (tool loop)                │
│                                                           │
│  KernelPromptTemplate                                     │
└────────────────────────┬─────────────────────────────────┘
                         │ api(CortexKernelCore)
┌────────────────────────▼─────────────────────────────────┐
│                  cortexkernel-core                        │
│  LimeIDL → Gluecodium → Kotlin/Swift bindings            │
└────────────────────────┬─────────────────────────────────┘
                         │ optional (app / demo)
┌────────────────────────▼─────────────────────────────────┐
│  CortexKernelAiLiteRtLm · CortexKernelMemory (future)     │
└──────────────────────────────────────────────────────────┘
```

---

## License

Licensed under the [Apache License 2.0](LICENSE).

## Maintainer

Gaurav Bansal ([@bgaurav7](https://github.com/bgaurav7))
