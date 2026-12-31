# EdgeKernel

An on-device agent kernel for LiteRT-LM. Not affiliated with Google.

> Thin Semantic Kernel–style orchestration SDK for on-device AI — Kotlin (Android) and Swift (iOS).

`EdgeKernel` is a lightweight orchestration SDK on top of [`edge-kernel-core`](../edge-kernel-core/README.md).
The SDK depends only on **EdgeKernelCore** (canonical types and contracts). Optional runtime modules
such as **EdgeKernelAI** are composed by your app or the included sample apps — not bundled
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
- [`docs/planning.md`](docs/planning.md) — Invoke filters, planner and group chat
- [`docs/diagnostics.md`](docs/diagnostics.md) — Performance and usage telemetry
- [`docs/architecture.md`](docs/architecture.md) — In-depth architectural details

---

## Installation

### Android — Gradle

`EdgeKernel` is distributed as a module inside this repository and is added as a composite
build (setup in [`docs/quickstart-android.md`](docs/quickstart-android.md)). Its native layer,
`edge-kernel-core` `0.1.0`, comes from Maven Central (not published yet).

```kotlin
// app/build.gradle.kts
dependencies {
    implementation("io.github.bgaurav7.edgekernel:edge-kernel-sdk")  // api-transitive: core only
}
```

For on-device LiteRT-LM inference, add the optional AAR
`io.github.bgaurav7.edgekernel:edge-kernel-ai:0.1.0` and register connectors from
`LiteRtLmConnectorFactory` (see [`docs/quickstart-android.md`](docs/quickstart-android.md) and the sample under `platforms/android/app`).

> Requires **Android API 28+** and a **64-bit device**.

### iOS — Swift Package Manager

```swift
// Package.swift
.package(path: "path/to/edge-kernel/platforms/ios/EdgeKernel")
```

Link native layers via `EdgeKernelCoreKit` / `EdgeKernelAIKit` from
`https://github.com/bgaurav7/edge-kernel-core` at `0.1.0` (see [`docs/quickstart-ios.md`](docs/quickstart-ios.md) for link vs
`import` rules).

> Requires **iOS 26.2+** and **Swift 6**.

---

## Quick Start

### Android (Kotlin)

```kotlin
// 1. Build the kernel (connector from LiteRtLmConnectorFactory or your own Core implementation)
val kernel = Kernel.builder()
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
let kernel = Kernel.builder()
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
cd platforms/android && ./gradlew :EdgeKernel:testDebugUnitTest

# iOS only
scripts/test-ios.sh
```

### Sample app: Examples and Lab

The sample app (`platforms/android/app`, `platforms/ios/EdgeKernelSample`) has two parts.

- **Examples**: Chat, Tools (asks before running a tool), Structured output, Vision, Audio, Planner, Group chat, Settings, Info.
- **Lab**: measurements on the device you hold. Each screen can share its result as one JSON text, and every run is also kept under **History**.

| Lab screen | Measures |
|---|---|
| Performance | Warm up, then N streamed runs (short or long prompt): first-token time, total time, tokens per second, memory change; min, median, p95, max, mean; thermal state; device block |
| Backends | The same short run on CPU, GPU, NPU and AUTO. A backend that cannot run shows as unavailable, with the reason |
| Accuracy | 10, 25 or 100 MMLU questions: score, time, score per subject. A reply that names no choice counts as wrong |
| EdgeMMEval | Text, image and audio rows of [EdgeMMEval](https://huggingface.co/datasets/bgaurav7/edge-mmeval): pass rate per modality and per sample |
| History | Past runs on this device; open one to read, share or delete its JSON |

A token is one streamed chunk. Time to first token is the time to the first chunk. Memory is the app's resident memory before and after a run. The backend column says what was asked for; the connector does not report which backend ran (AUTO is not resolved).

EdgeMMEval is not bundled (its images and audio carry their own licenses). Copy `data/test/` from the dataset to the device: `scripts/run-sample-android.sh` does it when the dataset repo is beside this one (or `EDGE_MMEVAL=<path>`); on iOS copy it to `Documents/edgemmeval/`. Without it the screen says where to put it. Tool-call, structured-output and multi-turn rows are core tests and are not run here.

The Lab logic (statistics, scoring, report JSON, history) is in `platforms/android/lab` and the Swift package `platforms/ios/EdgeKernelLab`, with unit tests: `make test a`, `scripts/test-ios.sh`.

### Sample app UI flows (Maestro)

[Maestro](https://docs.maestro.dev/getting-started/installing-maestro) flows in `maestro/` open every tab and every Lab screen, check that a declined tool call does not run, and that Chat, Structured output, Vision, Audio and the Lab screens answer. They need a real model, so CI does not run them. Install the sample and stage the model (`scripts/run-sample-ios.sh` or `run-sample-android.sh`), then:

```bash
make ui i                   # or: make ui a
MAESTRO_MISSING_MODEL=1 make ui i   # also checks the missing-model message; removes the staged model
```

---

## Architecture Overview

```
┌──────────────────────────────────────────────────────────┐
│                     Your Application                     │
└────────────────────────┬─────────────────────────────────┘
                         │ imports
┌────────────────────────▼─────────────────────────────────┐
│                    EdgeKernel SDK                       │
│                                                           │
│  KernelBuilder → EdgeKernel                            │
│       ├── PluginRegistry  ←→ KernelFunction              │
│       ├── ServiceRegistry ←→ Connectors                  │
│       └── ChatHistory (Multimodal)                        │
│                                                           │
│  ChatCompletionAgent                                      │
│       └── AutoFunctionCalling (tool loop)                │
│                                                           │
│  KernelPromptTemplate                                     │
└────────────────────────┬─────────────────────────────────┘
                         │ api(EdgeKernelCore)
┌────────────────────────▼─────────────────────────────────┐
│                  edge-kernel-core                        │
│  LimeIDL → Gluecodium → Kotlin/Swift bindings            │
└────────────────────────┬─────────────────────────────────┘
                         │ optional (app / sample)
┌────────────────────────▼─────────────────────────────────┐
│  EdgeKernelAI · EdgeKernelMemory (future)     │
└──────────────────────────────────────────────────────────┘
```

---

## License

Licensed under the [Apache License 2.0](LICENSE).

## Maintainer

Gaurav Bansal ([@bgaurav7](https://github.com/bgaurav7))
