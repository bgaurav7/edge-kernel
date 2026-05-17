# Quick Start — iOS

This guide takes you from zero to a working on-device chat conversation on iOS using
`CortexKernel`.

---

## Prerequisites

| Requirement | Version |
|---|---|
| Xcode | 15 or later |
| Swift | 6 |
| iOS Deployment Target | 17.0+ |
| `cortexkernel-core` | Sibling directory, xcframeworks built |

Clone both repos side by side:

```bash
git clone https://github.com/cortexswarm/cortexkernel-core
git clone https://github.com/cortexswarm/cortexkernel
```

---

## Step 1 — Build the native layer

```bash
cd cortexkernel-core

# Build xcframeworks (one-time, or when core changes)
make platform i

# Download a model (one-time)
make download-model gemma-4-e2b
```

---

## Step 2 — Add the SDK via Swift Package Manager

### Option A — Xcode project (recommended)

Open the demo project to see how it's wired:

```bash
open cortexkernel/platforms/ios/CortexKernelDemo.xcodeproj
```

For your own project, add the local package in **File → Add Package Dependencies…** →
**Add Local…** and point to `cortexkernel/platforms/ios/CortexKernel/`.

### Option B — Package.swift

```swift
// Package.swift
dependencies: [
    .package(path: "../cortexkernel/platforms/ios/CortexKernel"),
],
targets: [
    .target(
        name: "MyApp",
        dependencies: [
            .product(name: "CortexKernel", package: "CortexKernel"),
        ]
    ),
]
```

---

## Step 3 — Wire a connector

The SDK defines `ChatCompletionConnector` in the `CortexKernel` module. On-device inference
uses **CortexKernelAiLiteRtLm** (`LiteRtLmChatCompletion`), which implements the **Core**
connector API (`history` + `StreamingListener`).

Add optional SPM products to your app target (demo also links `CortexKernel`):

```swift
.product(name: "CortexKernelCoreKit", package: "CortexKernelCore"),
.product(name: "CortexKernelAiLiteRtLmKit", package: "CortexKernelAiLiteRtLm"),
```

**Link vs `import`:** Xcode links the `Kit` products above. In Swift source, use the module
that matches what you need (full rules in `cortexkernel-core/CONVENTIONS.md` §7):

| Link (`Package.swift` / Xcode) | Typical `import` |
|---|---|
| `CortexKernelCoreKit` | `import CortexKernelCore` |
| `CortexKernelAiLiteRtLmKit` | `import CortexKernelAiLiteRtLmKit` (factories) or `import CortexKernelAiLiteRtLm` (types only) |
| `CortexKernel` | `import CortexKernel` |

There is no `import CortexKernelCoreKit` — Core’s Kit wrapper is binary-only.

Create connectors via `LiteRtLmConnectorFactory` (`import CortexKernelAiLiteRtLmKit`). No
manual native load step is required on iOS.

```swift
import CortexKernelAiLiteRtLmKit

let modelPath = "/path/to/your/model.litertlm"
let chatConnector = LiteRtLmConnectorFactory.chatCompletion(modelPath: modelPath)
```

Stage a model with `make dev i` (copies into `Documents/litertlm/`). See
`CortexKernelDemo/Data/Connector/StreamingListenerBridge.swift` for Core
`StreamingListener` → async bridging.

SDK unit tests use in-target fakes — no LiteRT-LM binary required.

---

## Step 4 — Build the kernel

```swift
import CortexKernelAiLiteRtLmKit

let modelPath = "/path/to/your/model.litertlm"
let chatConnector = LiteRtLmConnectorFactory.chatCompletion(modelPath: modelPath)

let kernel = CortexKernel.builder()
    .withChatCompletion(chatConnector)
    .withEmbeddings(LiteRtLmConnectorFactory.embedding(modelPath: modelPath))
    .build()
```

Or use the DSL shorthand:

```swift
let kernel = Kernel { builder in
    builder.withChatCompletion(connector)
}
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

let kernelWithPlugins = CortexKernel.builder()
    .addConnector(connector)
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

## Run the demo app

```bash
# From cortexkernel/ root
make dev i
```

Or open in Xcode:

```bash
open platforms/ios/CortexKernelDemo.xcodeproj
```

Select your simulator or device, then press **Run** (⌘R).

---

---

## Run unit tests

```bash
# From cortexkernel/ root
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
