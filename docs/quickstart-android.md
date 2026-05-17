# Quick Start — Android

This guide takes you from zero to a working on-device chat conversation on Android using
`CortexKernel`.

---

## Prerequisites

| Requirement | Version |
|---|---|
| Android Studio | Hedgehog (2023.1) or later |
| Android Gradle Plugin | 8.x |
| Kotlin | 1.9+ |
| Min SDK | **28 (Android 9.0)** |
| Supported ABIs | **arm64-v8a, x86_64** (64-bit devices only) |
| `cortexkernel-core` | Sibling directory, AARs published to `mavenLocal` |

Clone both repos side by side:

```bash
git clone https://github.com/cortexswarm/cortexkernel-core
git clone https://github.com/cortexswarm/cortexkernel
```

---

## Step 1 — Build the native layer

```bash
cd cortexkernel-core

# Build AARs and publish to ~/.m2 (one-time, or when core changes)
make platform a

# Download a model (one-time)
make download-model gemma-4-e2b
```

---

## Step 2 — Add the SDK

In your project's `settings.gradle.kts`, add `mavenLocal()` and include the `:CortexKernel`
module:

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        mavenLocal()   // resolves cortexkernel-core AARs
        google()
        mavenCentral()
    }
}

include(":CortexKernel")
project(":CortexKernel").projectDir =
    file("../cortexkernel/platforms/android/CortexKernel")
```

In `app/build.gradle.kts`:

```kotlin
dependencies {
    implementation(project(":CortexKernel"))
}
```

---

## Step 3 — Wire a connector

`ChatCompletionConnector` is defined in **CortexKernelCore** and re-exported under
`com.cortexswarm.cortexkernel.connectors`. On-device inference comes from **CortexKernelAiLiteRtLm**
via `LiteRtLmConnectorFactory`, which returns a Core connector implementation.

Add the optional AAR to your app:

```kotlin
// app/build.gradle.kts
dependencies {
    implementation(project(":CortexKernel"))
    implementation(libs.cortexkernel.core)
    implementation(libs.cortexkernel.ai.litertlm)
}
```

Native libraries load automatically when you create connectors via
`com.cortexswarm.cortexkernel.ai.litertlm.LiteRtLmConnectorFactory` — no `Application` subclass
or `System.loadLibrary` calls are required.

```kotlin
import com.cortexswarm.cortexkernel.ai.litertlm.LiteRtLmConnectorFactory

val modelPath = "/path/to/your/model.litertlm"
val chatConnector = LiteRtLmConnectorFactory.chatCompletion(modelPath)
```

See `platforms/android/app/.../di/AppContainer.kt` for a full wiring example. Stage a `.litertlm`
model with `make dev a` (copies into `filesDir/litertlm/`).

For unit tests inside `:CortexKernel`, use in-memory fakes that implement **Core**
`ChatCompletionConnector` — no LiteRT-LM required. Use `runCompletionStreamingFlow` for `Flow`
streaming in tests.

---

## Step 4 — Build the kernel

```kotlin
val modelPath = "/path/to/your/model.litertlm"
val chatConnector = LiteRtLmConnectorFactory.chatCompletion(modelPath)

val kernel = CortexKernel.builder()
    .withChatCompletion(chatConnector)
    .withEmbeddings(LiteRtLmConnectorFactory.embedding(modelPath))
    .build()
```

Or use the shorthand factory:

```kotlin
val kernel = KernelFactory.createWithConnector(connector)
```

---

## Step 5 — Create an agent and chat

```kotlin
val agent = ChatCompletionAgent(
    kernel = kernel,
    instructions = "You are a helpful assistant.",
)

// ⚠️  invoke() performs on-device inference synchronously.
// Always call it on a background dispatcher — never on the main / UI thread:
viewModelScope.launch(Dispatchers.IO) {
    val response = agent.invoke("What is the capital of France?")
    println(response.text)   // → "Echo: What is the capital of France?"

    // Multi-turn — history is maintained automatically
    val r2 = agent.invoke("And what language do they speak there?")
    println(r2.text)

    // Reset conversation history to start a fresh session
    agent.reset()
}
```

---

## Step 6 — Add plugins for automatic tool calling

```kotlin
val weatherPlugin = Plugin.builder("Weather", "Provides weather data")
    .addFunction(kernelFunction(
        name = "getForecast",
        description = "Returns the current weather for a city",
        parameters = listOf(KernelParameterMetadata("city", "Name of the city")),
    ) { args ->
        FunctionResult.Success("Sunny, 28°C in ${args["city"]}")
    })
    .build()

val kernelWithPlugins = CortexKernel.builder()
    .withChatCompletion(chatConnector)
    .withPlugin(weatherPlugin)
    .build()

val agentWithPlugins = ChatCompletionAgent(
    kernel = kernelWithPlugins,
    instructions = "You are a weather assistant.",
)

viewModelScope.launch(Dispatchers.IO) {
    val response = agentWithPlugins.invoke("What's the weather in Mumbai?")
    println(response.text)
    response.toolCallLog.forEach { r ->
        println("  Tool: ${r.call.name}(${r.call.arguments}) → ${r.result}")
    }
}
```

---

## Step 7 — Enable streaming

Streaming requires a coroutine scope (e.g. `viewModelScope` in a ViewModel):

```kotlin
viewModelScope.launch(Dispatchers.IO) {
    agent.invokeStreaming("Tell me a short story.")
        .collect { chunk ->
            withContext(Dispatchers.Main) {
                if (!chunk.isFinal) {
                    uiText += chunk.textDelta   // update your UI state
                }
            }
        }
}
```

---

## Step 8 — Inspect diagnostics

```kotlin
viewModelScope.launch(Dispatchers.IO) {
    val response = agent.invoke("Explain quantum computing in one sentence.")
    response.diagnostics?.let { d ->
        Log.d("CortexKernel", "Tokens total: ${d.usage?.totalTokens}")
        Log.d("CortexKernel", "Time: ${d.timings?.totalMs} ms")
        Log.d("CortexKernel", "Iterations: ${d.timings?.iterationCount}")
        Log.d("CortexKernel", "Model: ${response.modelId}")
    }
}
```

---

## Run the demo app

```bash
# From cortexkernel/ root
make dev a
```

Or manually:

```bash
cd platforms/android
./gradlew :app:installDebug
adb shell am start -n com.cortexswarm.cortexkernel.demo/.presentation.MainActivity
```

---

---

## Run unit tests

```bash
# From cortexkernel/ root
make test a

# Or directly (from platforms/android/):
./gradlew :CortexKernel:testDebugUnitTest
./gradlew :app:testDebugUnitTest
```

---

## Next Steps

- [Prompt Templates](prompt-templates.md) — parameterised prompts
- [Plugins](plugins.md) — full plugin tutorial
- [Streaming](streaming.md) — UI integration and stop generation
- [Diagnostics](diagnostics.md) — full diagnostics reference
- [Architecture](architecture.md) — module breakdown
- [Thread Safety](thread-safety.md) — concurrency model and best practices
