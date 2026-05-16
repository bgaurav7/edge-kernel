# CortexKernel iOS Demo

The iOS demo application lives at:

```
platforms/ios/CortexKernelDemo/
```

It is an Xcode project that imports the `CortexKernel` Swift package from the
local `platforms/ios/CortexKernel/` path.

## Running the Demo

> **Prerequisites:** Complete the `cortexkernel-core` iOS xcframework build first.
> See `cortexkernel-core/README.md` → *iOS XCFrameworks* section.

1. Open `platforms/ios/CortexKernelDemo.xcodeproj` in Xcode.
2. Select your target device / simulator.
3. Build and run (`⌘R`).

## Planned Sample Apps

| Sample | Status | Description |
|---|---|---|
| `BasicChat` | TODO(MVP) | Simple single-turn chat with `ChatCompletionAgent` |
| `StreamingChat` | TODO(MVP) | Streaming token output via `AsyncThrowingStream` |
| `ToolCalling` | TODO(MVP) | Plugin registration + `AutoFunctionCalling` demo |
| `MultiAgent` | TODO(MVP+) | Coordinated `ChatCompletionAgent` handoff |
