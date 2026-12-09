# Quick Start — Android

This guide takes you from zero to a working on-device chat conversation on Android using
`EdgeKernel`.

---

## Prerequisites

| Requirement | Version |
|---|---|
| Android Studio | Hedgehog (2023.1) or later |
| Android Gradle Plugin | 8.x |
| Kotlin | 1.9+ |
| Min SDK | **28 (Android 9.0)** |
| Supported ABIs | **arm64-v8a, x86_64** (64-bit devices only) |
| `edge-kernel-core` | `0.1.0` from Maven Central (not published yet) |

Clone the SDK:

```bash
git clone https://github.com/bgaurav7/edge-kernel
```

---

## Step 1 — Get a model

The native libraries come from Maven Central, so there is nothing to build. Model files are
still downloaded with `edge-kernel-core`:

```bash
git clone https://github.com/bgaurav7/edge-kernel-core
cd edge-kernel-core
make download-model gemma-4-e2b
```

### Working on core and the SDK together

To build against a core checkout instead of Maven Central, pass its path. This is off by
default, and without it nothing local is read.

```bash
cd edge-kernel/platforms/android
./gradlew assembleDebug -Pedgekernel.corePath=/path/to/edge-kernel-core
```

Setting `EDGEKERNEL_CORE_PATH` does the same. Gradle then builds core's native code, so
core's build requirements apply, and core must use the same Android Gradle plugin version.

---

## Step 2 — Add the SDK

The SDK is not published, so add it as a composite build. It keeps its own version catalog.
(`include(":EdgeKernel")` with a `projectDir` does not work: the module needs that catalog.)

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

includeBuild("../edge-kernel/platforms/android") {
    name = "edge-kernel-sdk-build"
    dependencySubstitution {
        substitute(module("io.github.bgaurav7.edgekernel:edge-kernel-sdk"))
            .using(project(":EdgeKernel"))
    }
}
```

In `app/build.gradle.kts`:

```kotlin
dependencies {
    implementation("io.github.bgaurav7.edgekernel:edge-kernel-sdk")
}
```

Your project must use the same Android Gradle plugin version as the SDK (8.13.2).

---

## Step 3 — Wire a connector

`ChatCompletionConnector` is defined in **EdgeKernelCore** and re-exported under
`io.github.bgaurav7.edgekernel.connectors`. On-device inference comes from **EdgeKernelAI**
via `LiteRtLmConnectorFactory`, which returns a Core connector implementation.

Add the optional AAR to your app:

```kotlin
// app/build.gradle.kts
dependencies {
    implementation("io.github.bgaurav7.edgekernel:edge-kernel-sdk")
    implementation("io.github.bgaurav7.edgekernel:edge-kernel-core:0.1.0")
    implementation("io.github.bgaurav7.edgekernel:edge-kernel-ai:0.1.0")
}
```

Native libraries load automatically when you create connectors via
`io.github.bgaurav7.edgekernel.ai.litertlm.LiteRtLmConnectorFactory` — no `Application` subclass
or `System.loadLibrary` calls are required.

```kotlin
import io.github.bgaurav7.edgekernel.ai.litertlm.LiteRtLmConnectorFactory

val modelPath = "/path/to/your/model.litertlm"
val chatConnector = LiteRtLmConnectorFactory.chatCompletion(modelPath)
```

See `platforms/android/app/.../di/AppContainer.kt` for a full wiring example. Stage a `.litertlm`
model with `make dev a` (copies into `filesDir/litertlm/`).

For unit tests inside `:EdgeKernel`, use in-memory fakes that implement **Core**
`ChatCompletionConnector` — no LiteRT-LM required. Use `runCompletionStreamingFlow` for `Flow`
streaming in tests.

---

## Step 4 — Build the kernel

```kotlin
val modelPath = "/path/to/your/model.litertlm"
val chatConnector = LiteRtLmConnectorFactory.chatCompletion(modelPath)

val kernel = Kernel.builder()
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

val kernelWithPlugins = Kernel.builder()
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
        Log.d("EdgeKernel", "Tokens total: ${d.usage?.totalTokens}")
        Log.d("EdgeKernel", "Time: ${d.timings?.totalMs} ms")
        Log.d("EdgeKernel", "Iterations: ${d.timings?.iterationCount}")
        Log.d("EdgeKernel", "Model: ${response.modelId}")
    }
}
```

---

## Run the sample app

```bash
# From edge-kernel/ root
make dev a
```

Or manually:

```bash
cd platforms/android
./gradlew :app:installDebug
adb shell am start -n io.github.bgaurav7.edgekernel.sample/.presentation.MainActivity
```

---

---

## Run unit tests

```bash
# From edge-kernel/ root
make test a

# Or directly (from platforms/android/):
./gradlew :EdgeKernel:testDebugUnitTest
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
