# CortexKernel

> Thin orchestration SDK for on-device AI — Kotlin (Android) and Swift (iOS).

`cortexkernel` exposes a **Semantic Kernel–style API** on top of
[`cortexkernel-core`](../cortexkernel-core/README.md), which provides the C++
inference engine, LiteRT-LM connector, and Gluecodium-generated mobile bindings.

---

## Architecture

```
Your App
  └── CortexKernel  (this repo)
        └── cortexkernel-core  (C++ engine + mobile bindings)
```

See [`docs/architecture.md`](docs/architecture.md) for a detailed breakdown of
every module and its responsibilities.

---

## MVP Components

| Component | Android Package | Swift Folder |
|---|---|---|
| `CortexKernel` | `kernel/` | `Kernel/` |
| `KernelBuilder` | `kernel/` | `Kernel/` |
| `ServiceRegistry` | `kernel/` | `Kernel/` |
| `ChatCompletionAgent` | `agents/` | `Agents/` |
| `Plugin` / `KernelFunction` | `plugins/` | `Plugins/` |
| `PluginRegistry` | `plugins/` | `Plugins/` |
| `AutoFunctionCalling` | `plugins/` | `Plugins/` |
| `ChatHistory` | `history/` | `History/` |
| `KernelPromptTemplate` | `templates/` | `Templates/` |
| `ChatCompletionConnector` | `connectors/` | `Connectors/` |

---

## Repository Structure

```
cortexkernel/
├── docs/
│   └── architecture.md
├── samples/
│   ├── android/README.md   ← planned sample apps
│   └── ios/README.md
└── platforms/
    ├── android/
    │   ├── CortexKernel/   ← Android library module
    │   │   └── src/main/kotlin/com/cortexswarm/cortexkernel/
    │   │       ├── kernel/
    │   │       ├── agents/
    │   │       ├── plugins/
    │   │       ├── history/
    │   │       ├── templates/
    │   │       ├── connectors/
    │   │       └── planning/
    │   └── app/            ← Android demo app
    └── ios/
        ├── CortexKernel/   ← Swift Package
        │   └── Sources/CortexKernel/
        │       ├── Kernel/
        │       ├── Agents/
        │       ├── Plugins/
        │       ├── History/
        │       ├── Templates/
        │       ├── Connectors/
        │       └── Planning/
        └── CortexKernelDemo/  ← iOS demo app (Xcode project)
```

---

## Getting Started

### Prerequisites

1. Complete the `cortexkernel-core` native build (NDK, LiteRT-LM, Gluecodium).
   See [`cortexkernel-core/README.md`](../cortexkernel-core/README.md).

### Android

`cortexkernel` consumes `cortexkernel-core` as published **AARs** from the local
Maven cache. Publish them once before opening the project:

```bash
# 1. Publish cortexkernel-core AARs to ~/.m2
cd ../cortexkernel-core/platforms/android
./gradlew publishToMavenLocal

# 2. Build / run the demo app
cd ../../cortexkernel/platforms/android
./gradlew :CortexKernel:assembleDebug
./gradlew :app:installDebug
```

### iOS

`cortexkernel` consumes `cortexkernel-core` as a local **SPM binary package**
(xcframeworks). Build them once, then Xcode / SPM resolves them automatically:

```bash
# 1. Build xcframeworks
cd ../cortexkernel-core && make ios

# 2. Open the demo in Xcode — SPM resolves the local package automatically
open platforms/ios/CortexKernelDemo.xcodeproj
```

---

## Status

| Feature | Status |
|---|---|
| Repository scaffolding | ✅ Done |
| Package / folder structure | ✅ Done |
| Build configuration | ✅ Done |
| Placeholder source stubs | ✅ Done |
| Demo app dependency wiring | ✅ Done |
| MVP implementation | 🔜 Next |

---

## License

See [`cortexkernel-core`](../cortexkernel-core) for license details.
