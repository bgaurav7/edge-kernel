# Quick Start — iOS

This guide takes you from zero to a working on-device chat conversation on iOS using
`EdgeKernel`.

---

## Prerequisites

| Requirement | Version |
|---|---|
| Xcode | 26.2 or later |
| Swift | 6 |
| iOS Deployment Target | 26.2+ (required by core 0.1.0) |
| `edge-kernel-core` | 0.1.0, downloaded by Swift Package Manager |

Clone both repos side by side (the core checkout is only needed for model files):

```bash
git clone https://github.com/bgaurav7/edge-kernel-core
git clone https://github.com/bgaurav7/edge-kernel
```

---

## Step 1 — Get a model

```bash
cd edge-kernel-core
make download-model gemma-4-e2b
```

The native libraries are not built locally: they come from the core release.

### Building against a local core (when changing both)

```bash
cd edge-kernel-core && make platform i
EDGEKERNEL_CORE_PATH="$PWD" ../edge-kernel/scripts/test-ios.sh
```

This switches the SDK package only. The sample Xcode project always uses the release, so
do not set the variable when building the sample.

---

## Step 2 — Add the SDK via Swift Package Manager

### Option A — Xcode project (recommended)

Open the sample project to see how it's wired:

```bash
open edge-kernel/platforms/ios/EdgeKernelSample.xcodeproj
```

For your own project, add the local package in **File → Add Package Dependencies…** →
**Add Local…** and point to `edge-kernel/platforms/ios/EdgeKernel/`.

### Option B — Package.swift

```swift
// Package.swift
dependencies: [
    .package(path: "../edge-kernel/platforms/ios/EdgeKernel"),
],
targets: [
    .target(
        name: "MyApp",
        dependencies: [
            .product(name: "EdgeKernel", package: "EdgeKernel"),
        ]
    ),
]
```

---

## Step 3 — Wire a connector

`ChatCompletionConnector` is defined in **EdgeKernelCore**. On-device inference uses
**EdgeKernelAI** via `LiteRtLmConnectorFactory`, which returns Core connector implementations.

Add optional SPM products to your app target (sample also links `EdgeKernel`):

```swift
// in dependencies:
.package(url: "https://github.com/bgaurav7/edge-kernel-core", exact: "0.1.0"),
// in your target:
.product(name: "EdgeKernelCoreKit", package: "edge-kernel-core"),
.product(name: "EdgeKernelAIKit", package: "edge-kernel-core"),
```

**Link vs `import`:** Xcode links the `Kit` products above. In Swift source, use the module
that matches what you need (full rules in `edge-kernel-core/CONVENTIONS.md` §7):

| Link (`Package.swift` / Xcode) | Typical `import` |
|---|---|
| `EdgeKernelCoreKit` | `import EdgeKernelCoreKit` |
| `EdgeKernelAIKit` | `import EdgeKernelAIKit` (factories) or `import EdgeKernelAI` (types only) |
| `EdgeKernel` | `import EdgeKernel` |

`EdgeKernelCoreKit` re-exports the `EdgeKernelCore` binary module.

Create connectors via `LiteRtLmConnectorFactory` (`import EdgeKernelAIKit`). No
manual native load step is required on iOS.

```swift
import EdgeKernelAIKit

let modelPath = "/path/to/your/model.litertlm"
let chatConnector = LiteRtLmConnectorFactory.chatCompletion(modelPath: modelPath)
```

Stage a model with `make dev i` (copies into `Documents/litertlm/`). Streaming uses SDK extensions on
`ChatCompletionConnector` (`runCompletionStreaming` → `AsyncThrowingStream`).

SDK unit tests use in-target fakes implementing Core `ChatCompletionConnector` — no LiteRT-LM binary required.

---

## Step 4 — Build the kernel

```swift
import EdgeKernelAIKit

let modelPath = "/path/to/your/model.litertlm"
let chatConnector = LiteRtLmConnectorFactory.chatCompletion(modelPath: modelPath)

let kernel = Kernel.builder()
    .withChatCompletion(chatConnector)
    .withEmbeddings(LiteRtLmConnectorFactory.embedding(modelPath: modelPath))
    .build()
```

---


## Step 5 — Create an agent and chat

```swift
let agent = ChatCompletionAgent(
    kernel: kernel,
    instructions: "You are a helpful assistant."
)

// Single-turn
let response = try agent.invoke("What is the capital of France?")
print(response.text)   // → "Echo: What is the capital of France?"

// Multi-turn — history is maintained automatically
let r2 = try agent.invoke("And what language do they speak there?")
print(r2.text)

// Reset conversation history to start a fresh session
agent.reset()
```

---

## Step 6 — Add plugins for automatic tool calling

```swift
let weatherPlugin = Plugin(name: "Weather", description: "Provides weather data")
    .addFunction(KernelFunctionDefinition(
        metadata: KernelFunctionMetadata(
            pluginName: "Weather",
            name: "getForecast",
            description: "Returns the current weather for a city",
            parameters: [
                KernelParameterMetadata(name: "city", description: "Name of the city")
            ]
        ),
        handler: { args in
            .success("Sunny, 28°C in \(args["city"] ?? "?")")
        }
    ))

let kernelWithPlugins = Kernel.builder()
    .withChatCompletion(chatConnector)
    .withPlugin(weatherPlugin)
    .build()

let agentWithPlugins = ChatCompletionAgent(
    kernel: kernelWithPlugins,
    instructions: "You are a weather assistant."
)

let response = try agentWithPlugins.invoke("What's the weather in Mumbai?")
print(response.text)
for record in response.toolCallLog {
    print("  Tool: \(record.call.name)(\(record.call.arguments)) → \(record.result)")
}
```

---

## Step 7 — Enable streaming

```swift
Task {
    let stream = try agent.invokeStreaming("Tell me a short story.")
    for try await chunk in stream {
        if !chunk.isFinal {
            await MainActor.run {
                uiText += chunk.textDelta   // update your @State / @Published
            }
        }
    }
}
```

In SwiftUI with `@State`:

```swift
@State private var response: String = ""

Button("Send") {
    Task {
        let stream = try agent.invokeStreaming(inputText)
        for try await chunk in stream where !chunk.isFinal {
            response += chunk.textDelta
        }
    }
}
```

---

## Step 8 — Inspect diagnostics

```swift
let response = try agent.invoke("Explain quantum computing in one sentence.")

if let d = response.diagnostics {
    print("Tokens total: \(d.usage?.totalTokens ?? 0)")
    print("Time: \(d.timings?.totalMs ?? 0) ms")
    print("Iterations: \(d.timings?.iterationCount ?? 0)")
    print("Model: \(response.modelId ?? "-")")
}
```

---

## Run the sample app

```bash
# From edge-kernel/ root
make dev i
```

Or open in Xcode:

```bash
open platforms/ios/EdgeKernelSample.xcodeproj
```

Select your simulator or device, then press **Run** (⌘R).

---

---

## Run unit tests

```bash
# From edge-kernel/ root
make test i

# Or directly:
scripts/test-ios.sh
```

---

## Next Steps

- [Prompt Templates](prompt-templates.md) — parameterised prompts
- [Plugins](plugins.md) — full plugin tutorial
- [Streaming](streaming.md) — UI integration and stop generation
- [Diagnostics](diagnostics.md) — full diagnostics reference
- [Architecture](architecture.md) — module breakdown
- [Concurrency](concurrency.md) — iOS concurrency patterns and thread-safety
- [Thread Safety](thread-safety.md) — cross-platform thread-safety reference
