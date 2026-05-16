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

1. Clone **`cortexkernel-core`** as a sibling of this repo (or set `CORE_ROOT` to
   its path). Native AARs, xcframeworks, and models live there.
2. One-time setup in core (deps, platform, model). See
   [`cortexkernel-core/README.md`](../cortexkernel-core/README.md).

```bash
# One-time (or when core/native bits change) — in cortexkernel-core/
cd ../cortexkernel-core
make platform a|i              # or: make platform  (both)
make download-model gemma-4-e2b
```

From the **`cortexkernel`** repo root, **`make dev`** only builds and runs the demo
(assumes core `platform` + model are already done):

```bash
make dev a              # Android demo: build, install, logcat
make dev i              # iOS demo: Simulator/device, logs
make dev a m=gemma-3-1b # model must already exist under core third_party/models/
make                    # help
```

### Android (manual)

`cortexkernel` consumes `cortexkernel-core` as published **AARs** from Maven
Local (after `make platform a` in cortexkernel-core):

```bash
cd platforms/android
./gradlew :app:assembleDebug
./gradlew :app:installDebug
```

### iOS (manual)

`cortexkernel` consumes `cortexkernel-core` xcframeworks via local SPM packages
(after `make platform i` in cortexkernel-core):

```bash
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
