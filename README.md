# CortexKernel

> Thin Semantic Kernel–style orchestration SDK for on-device AI — Kotlin (Android) and Swift (iOS).

`CortexKernel` provides a developer-friendly API for building conversational AI features on top of [`cortexkernel-core`](../cortexkernel-core/README.md) — the C++ inference engine, LiteRT-LM connector, and Gluecodium-generated mobile bindings.

---

## Key Features

| Feature | Description |
|---|---|
| **Kernel + Builder** | Fluent builder / DSL to wire connectors and plugins |
| **ChatCompletionAgent** | Stateful multi-turn chat with automatic history management |
| **Prompt Templates** | `{{variable}}` interpolation for reusable, parameterised prompts |
| **Plugin System** | Register native functions the model can call |
| **Automatic Tool Calling** | Full model ↔ tool dispatch loop with configurable iteration cap |
| **Streaming Responses** | Token-by-token updates via `Flow` (Kotlin) / `AsyncThrowingStream` (Swift) |
| **Diagnostics & Model Info** | Token usage, timings, tool-call log, thinking content, model metadata |
| **Platform Parity** | Kotlin and Swift APIs mirror each other; docs and samples are consistent |

---

## Installation

### Android — Gradle

`CortexKernel` is distributed as a module inside this repository. Add the `:CortexKernel`
module to your project (or publish to Maven Local from `cortexkernel-core` first).

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        mavenLocal()   // cortexkernel-core AARs
        google()
        mavenCentral()
    }
}
```

```kotlin
// app/build.gradle.kts
dependencies {
    implementation(project(":CortexKernel"))
}
```

One-time native setup (after cloning `cortexkernel-core` as a sibling directory):

```bash
cd ../cortexkernel-core
make platform a          # build AARs → publish to mavenLocal
make download-model gemma-4-e2b
```

> Requires **Android API 28+** (Android 9.0) and a **64-bit device** (arm64-v8a or x86_64).

### iOS — Swift Package Manager

`CortexKernel` is a local Swift package under `platforms/ios/CortexKernel/`. Open the
Xcode project or add the package path in your `Package.swift`:

```swift
// Package.swift
.package(path: "path/to/cortexkernel/platforms/ios/CortexKernel")
```

One-time native setup:

```bash
cd ../cortexkernel-core
make platform i          # build xcframeworks
make download-model gemma-4-e2b
```

Then open the Xcode project:

```bash
open platforms/ios/CortexKernelDemo.xcodeproj
```

> Requires **iOS 17+** and **Swift 6**.

---

## Quick Start

### Android (Kotlin)

```kotlin
// 1. Define a plugin
val weatherPlugin = Plugin.builder("Weather", "Provides weather data")
    .addFunction(kernelFunction(
        name = "getForecast",
        description = "Returns weather for a city",
        parameters = listOf(KernelParameterMetadata("city", "City name")),
    ) { args -> FunctionResult.Success("Sunny, 30°C in ${args["city"]}") })
    .build()

// 2. Build the kernel
val kernel = CortexKernel.builder()
    .addChatCompletionConnector(connector)      // ChatCompletionConnector from cortexkernel-core
    .addEmbeddingConnector(embeddingConnector)  // Optional EmbeddingConnector
    .addPlugin(weatherPlugin)
    .build()

// 3. Create the agent
val agent = ChatCompletionAgent(
    kernel = kernel,
    instructions = "You are a helpful assistant.",
)

// 4. Chat  ⚠️ invoke() is synchronous — call on a background dispatcher
val response = withContext(Dispatchers.IO) { agent.invoke("What's the weather in Mumbai?") }
println(response.text)

// 5. Inspect tool calls
response.toolCallLog.forEach { record ->
    println("Called: ${record.call.name}(${record.call.arguments}) → ${record.result}")
}

// 6. Reset conversation history when starting a new session
agent.reset()
```

### iOS (Swift)

```swift
// 1. Define a plugin
let weatherPlugin = Plugin(name: "Weather", description: "Provides weather data")
    .addFunction(KernelFunctionDefinition(
        metadata: KernelFunctionMetadata(
            pluginName: "Weather",
            name: "getForecast",
            description: "Returns weather for a city",
            parameters: [KernelParameterMetadata(name: "city", description: "City name")]
        ),
        handler: { args in .success("Sunny, 30°C in \(args["city"] ?? "?")") }
    ))

// 2. Build the kernel
let kernel = CortexKernel.builder()
    .addChatCompletionConnector(connector)      // ChatCompletionConnector from cortexkernel-core
    .addEmbeddingConnector(embeddingConnector)  // Optional EmbeddingConnector
    .addPlugin(weatherPlugin)
    .build()

// 3. Create the agent
let agent = ChatCompletionAgent(
    kernel: kernel,
    instructions: "You are a helpful assistant."
)

// 4. Chat
let response = try agent.invoke("What's the weather in Mumbai?")
print(response.text)

// 5. Inspect tool calls
for record in response.toolCallLog {
    print("Called: \(record.call.name)(\(record.call.arguments)) → \(record.result)")
}

// 6. Reset conversation history when starting a new session
agent.reset()
```

> See [`docs/quickstart-android.md`](docs/quickstart-android.md) and [`docs/quickstart-ios.md`](docs/quickstart-ios.md) for full end-to-end guides.

---

## Prompt Templates

`KernelPromptTemplate` supports `{{variable}}` interpolation:

```kotlin
// Android
val template = KernelPromptTemplate(
    name = "Translate",
    template = "Translate the following text to {{language}}:\n\n{{input}}",
)

val response = agent.invoke(
    template = template,
    variables = mapOf("language" to "French", "input" to "Hello, world!"),
)
println(response.text)
```

```swift
// iOS
let template = KernelPromptTemplate(
    name: "Translate",
    template: "Translate the following text to {{language}}:\n\n{{input}}"
)

let response = try agent.invoke(
    template: template,
    variables: ["language": "French", "input": "Hello, world!"]
)
print(response.text)
```

> See [`docs/prompt-templates.md`](docs/prompt-templates.md) for the full tutorial.

---

## Plugins

Define a plugin with one or more callable functions:

```kotlin
// Android
val weatherPlugin = Plugin.builder("Weather", "Provides weather data")
    .addFunction(kernelFunction(
        name = "getForecast",
        description = "Returns the weather forecast for a city",
        parameters = listOf(KernelParameterMetadata("city", "Name of the city")),
    ) { args ->
        FunctionResult.Success("Sunny, 28°C in ${args["city"]}")
    })
    .build()

val kernel = CortexKernel.builder()
    .addConnector(connector)
    .addPlugin(weatherPlugin)
    .build()
```

```swift
// iOS
let weatherPlugin = Plugin(name: "Weather", description: "Provides weather data")
    .addFunction(KernelFunctionDefinition(
        metadata: KernelFunctionMetadata(
            pluginName: "Weather",
            name: "getForecast",
            description: "Returns the weather forecast for a city",
            parameters: [KernelParameterMetadata(name: "city", description: "Name of the city")]
        ),
        handler: { args in .success("Sunny, 28°C in \(args["city"] ?? "?")") }
    ))

let kernel = CortexKernel.builder()
    .addConnector(connector)
    .addPlugin(weatherPlugin)
    .build()
```

> See [`docs/plugins.md`](docs/plugins.md) for the full plugin tutorial.

---

## Automatic Tool Calling

When plugins are registered, `ChatCompletionAgent` automatically drives the model ↔ tool
loop — no extra code required:

```kotlin
// Android
val response = agent.invoke(
    userMessage = "What's the weather in Mumbai?",
    options = AgentInvokeOptions(maxToolIterations = 5),
)

// Tool call log is populated automatically
response.toolCallLog.forEach { println("${it.call.name} → ${it.result}") }
```

The loop runs until the model returns a final text response or `maxToolIterations` is reached.

---

## Streaming Responses

### Android (Kotlin / Coroutines)

```kotlin
lifecycleScope.launch {
    agent.invokeStreaming("Tell me a story about robots.")
        .collect { chunk ->
            if (!chunk.isFinal) print(chunk.textDelta)
        }
}
```

### iOS (Swift Concurrency)

```swift
Task {
    let stream = try agent.invokeStreaming("Tell me a story about robots.")
    for try await chunk in stream {
        if !chunk.isFinal { print(chunk.textDelta, terminator: "") }
    }
}
```

### Cross-Platform Streaming Type Parity

| Concept | Android | iOS |
|---|---|---|
| Chunk type (connector) | `StreamChunk` (CortexKernelCore) | `StreamChunk` (CortexKernelCore) |
| Chunk type (agent) | `StreamChunk` (Core) | `StreamChunk` (Core) |
| Stream container | `Flow<StreamChunk>` | `AsyncThrowingStream<StreamChunk, Error>` |

Both platform SDKs expose `textDelta` and `isFinal` as extension properties on `StreamChunk` for UI consumption.

> See [`docs/streaming.md`](docs/streaming.md) for UI integration patterns and stop-generation support.

---

## Diagnostics & Model Info

Every `AgentResponse` carries an `AgentDiagnostics` payload:

```kotlin
// Android
val response = agent.invoke("What's the capital of France?")

response.diagnostics?.let { d ->
    println("Tokens: ${d.usage?.totalTokens}")
    println("Time:   ${d.timings?.totalMs} ms")
    println("Model:  ${response.modelId}")
    d.toolCalls.forEach { println("Tool: ${it.call.name}") }
    d.thinking?.let { println("Thinking: $it") }
}
```

```swift
// iOS
let response = try agent.invoke("What's the capital of France?")

if let d = response.diagnostics {
    print("Tokens: \(d.usage?.totalTokens ?? 0)")
    print("Time:   \(d.timings?.totalMs ?? 0) ms")
    print("Model:  \(response.modelId ?? "-")")
    d.toolCalls.forEach { print("Tool: \($0.call.name)") }
    if let thinking = d.thinking { print("Thinking: \(thinking)") }
}
```

> See [`docs/diagnostics.md`](docs/diagnostics.md) for the full diagnostics reference.

---

## Running Tests

```bash
# All platforms
make test

# Android only
make test a
# or directly:
./gradlew :platforms:android:CortexKernel:testDebugUnitTest
./gradlew :platforms:android:app:testDebugUnitTest

# iOS only
make test i
# or directly:
scripts/test-ios.sh
```

---

## Demo App

Both platforms ship a unified chat app under `platforms/android/app/` and
`platforms/ios/CortexKernelDemo/`. The app demonstrates all SDK features:

| Tab | Feature |
|---|---|
| **Chat** | Multi-turn conversation, streaming, stop generation |
| **Settings** | System instructions, prompt templates, plugin toggles, temperature |
| **Diagnostics** | Token usage, tool-call log, timings, thinking content, model info |

Run with:

```bash
make dev a    # Android — build, install, logcat
make dev i    # iOS — Simulator, logs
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
│  C++ engine: LiteRT-LM inference, memory, tokenizer      │
│                                                           │
│  Android: AAR (CortexKernelCore, Memory, AiLiteRtLm)    │
│  iOS:     XCFrameworks (same modules)                    │
└──────────────────────────────────────────────────────────┘
```

See [`docs/architecture.md`](docs/architecture.md) for the full module-by-module breakdown.

---

## Repository Structure

```
cortexkernel/
├── docs/
│   ├── architecture.md
│   ├── quickstart-android.md
│   ├── quickstart-ios.md
│   ├── plugins.md
│   ├── prompt-templates.md
│   ├── streaming.md
│   ├── diagnostics.md
│   ├── qa-checklist.md
│   └── release-readiness.md
├── platforms/
│   ├── android/
│   │   ├── CortexKernel/   ← Android library module
│   │   └── app/            ← Android demo app
│   └── ios/
│       ├── CortexKernel/   ← Swift Package
│       └── CortexKernelDemo/ ← iOS demo app (Xcode project)
└── Makefile
```

---

## Thanks

`CortexKernel` is inspired by [Microsoft Semantic Kernel](https://github.com/microsoft/semantic-kernel).
The orchestration model — `Kernel`, `ChatCompletionAgent`, `Plugin`, `KernelFunction`, `KernelPromptTemplate` —
follows Semantic Kernel's design, adapted for on-device inference on Android and iOS.

---

## License

See [`cortexkernel-core`](../cortexkernel-core) for license details.
