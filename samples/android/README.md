# CortexKernel Android Demo

The Android demo application lives at:

```
platforms/android/app/
```

It is a Gradle module inside the `platforms/android/` project and depends on the
`:CortexKernel` library module via a project dependency.

## Running the Demo

> **Prerequisites:** Complete the `cortexkernel-core` native build first so the
> composite-build dependency substitution can resolve the AAR modules.
> See `cortexkernel-core/README.md` for setup instructions.

```bash
# From platforms/android/
./gradlew :app:installDebug
```

## Planned Sample Apps

| Sample | Status | Description |
|---|---|---|
| `basic-chat` | TODO(MVP) | Simple single-turn chat with `ChatCompletionAgent` |
| `streaming-chat` | TODO(MVP) | Streaming token output via `Flow` |
| `tool-calling` | TODO(MVP) | Plugin registration + `AutoFunctionCalling` demo |
| `multi-agent` | TODO(MVP+) | Coordinated `ChatCompletionAgent` handoff |
