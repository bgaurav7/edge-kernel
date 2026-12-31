# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### SDK: invoke filter, planner, group chat (M6)
- `InvokeFilter` wraps one `ChatCompletionAgent.invoke` (rewrite the prompt, block, cap, log). `KernelBuilder.withInvokeFilter`. `invokeStreaming` refuses a kernel that has invoke filters.
- `SequentialPlanner`: the model plans tool steps as JSON; the plan is checked as a whole (valid, at most `maxSteps`, tools registered) and runs through the function filters, stopping at the first error. It requires an `approve` callback, asked before each step. `Planner` is now `createPlan(goal)`.
- `GroupChat`: agents take turns round-robin on a shared transcript, with a turn cap, a stop predicate and `cancel()`.
- Examples tab: **Planner** and **Group chat** screens on both platforms, with Maestro flows. See `docs/planning.md`.

### Sample apps: full Lab
- Lab adds **Backends** (CPU, GPU, NPU, AUTO side by side; unavailable shows as unavailable), **Accuracy** (MMLU, score per subject), **EdgeMMEval** (text, image and audio rows, pass rate per modality) and **History** (past runs, share or delete). `mmlu_subset.json` moved here from core; its source is recorded in `NOTICE` as unverified.
- EdgeMMEval is staged by hand like the model (`scripts/run-sample-android.sh` copies it from a sibling `edge-mmeval`).
### Sample apps: Lab Performance
- Lab tab: a **Performance** screen on both platforms. Warm up, then time N streamed generations (short or long prompt): per run first-token time, total time, tokens, tokens per second and memory change; summary with min, median, p95, max and mean; memory flagged stable under 50 MB; thermal state at start and end.
- Device block (manufacturer, model, OS, chip, architecture, RAM, cores, thermal) and a **Share report (JSON)** button.
- Lab logic is its own module: `platforms/android/lab` and the Swift package `platforms/ios/EdgeKernelLab`, with unit tests for the statistics and the report. A token is one streamed chunk, as in the old bench.

### Sample apps: Vision and Audio
- Vision (pick an image) and Audio (record a 16 kHz mono WAV clip) screens in the Examples tab on both platforms. Each asks the model one question about the input and checks `validateCapabilities()` first.
- The sample asks for microphone access (`RECORD_AUDIO`, `NSMicrophoneUsageDescription`).

### Save and restore chat history (M7)
- `ChatHistory.toJson()` and `ChatHistory.fromJson(json)` (Swift: `toJson()` and `ChatHistory(json:)`) turn a conversation, including tool calls and results, into JSON and back; restored system messages are dropped unless `trustSystem` is set. Resume a conversation by building a new `AgentThread` with the same id and the restored history; the first reply is slower because the model re-reads the history.
- The SDK does not write files. Where the JSON is stored, encrypted and deleted is the app's choice.
- Images and audio are not saved (files get large); they come back as `[image omitted]` or `[audio omitted]` text.
- Broken JSON or a newer file version throws `HistoryFormatException` (Swift: `HistoryFormatError`) and changes nothing.
- Not in this change: saving the model's KV cache, traces, background execution.

### Sample apps: Structured output
- A Structured output screen on both platforms: free text in, one record out. The model is held to a JSON schema (`invokeWithSchema`) and the reply is checked before it is shown.
- Tools and Structured output now live in one **Examples** tab (a list), so more examples can be added without crowding the tab bar.
- Android shows where to stage the model instead of crashing when it is missing. The missing-model Maestro flow now runs on both platforms.

### Sample apps: Chat on AgentThread
- Chat now runs on an `AgentThread` on both platforms: each conversation has its own runtime session, Stop cancels that session only, and Clear closes it and starts a new one. Tools keeps its own connector, so Chat's Stop no longer reaches a Tools run.

### Sample apps: Tools
- Maestro UI flows in `maestro/` (tabs, tool approval, missing model), run with `scripts/maestro-sample.sh`. Not run in CI: they need a real model.
- A Tools screen on both platforms: a function filter asks before a tool runs. A declined call does not run and the model gets the refusal.

### Changed
- **Sample apps**: the demo apps are now the sample apps (`EdgeKernelSample`, app id `io.github.bgaurav7.edgekernel.sample`) with a Lab tab. The Lab screens are not built yet.

### Added
- **Runtime sessions doc**: New [docs/runtime.md](docs/runtime.md) covering sessions, cancel and limits. `SessionHandle.close()` is idempotent.
- **Runtime tests**: Real-runtime session tests on iOS; cancel tests that fail when cancellation is ignored.
- **Embedding docs**: New [docs/embeddings.md](docs/embeddings.md) and demo Info-tab embedding smoke test.
- **Streaming metadata convention**: Final `StreamChunk` metadata carries token usage (`usage.*` keys) and tool-call fragments for `InferenceResult` reconstruction.
- **ToolCallChunkAssembler tests**: Dedicated Android/iOS unit suites for incremental tool-call assembly.
- **Audio capability tests**: `validateCapabilities()` coverage for unsupported/supported audio histories.
- **Multimodal Support**: Added `addUserImage` and `addUserAudio` to `ChatHistory` for vision and audio capabilities.
- **Streaming Tool-Call Assembly**: Introduced `ToolCallChunkAssembler` to correctly merge partial tool-call tokens during streaming.
- **Structured Output APIs**: Added `invokeJson`, `invokeWithSchema`, and `invokeWithRegex` to `ChatCompletionAgent` for constrained decoding.
- **Capability-Aware Validation**: Added `validateCapabilities()` to `ChatCompletionAgent` to verify model features (Vision/Audio) before execution.
- **Enriched Plugin Schemas**: `ToolDefinition` now supports `enumValues` and `returnDescription`, populated from plugin metadata.
- **Embedding Generation**: Added `generateEmbedding` and `generateEmbeddings` to `CortexKernel` for vector search use cases.
- **KernelBuilder Extensions**: Added `withEmbeddings` to `KernelBuilder` for easy registration of embedding connectors.

### Changed
- **Rebrand**: LiteKernel is now EdgeKernel. Packages (`io.github.bgaurav7.edgekernel`), Maven artifacts (`edge-kernel-core`, `-memory`, `-ai`), Swift modules, the C++ namespace `edgekernel` and `EDGEKERNEL_*` flags are renamed. No compatibility aliases.
- **Session options**: `keepAliveSeconds` is removed (it never had an effect).
- **Swift `withSession`**: closes the session on return or throw, as documented.
- **iOS `runCompletion`**: a streaming error now yields an error result instead of an empty success.
- **Scripted test connectors**: repeat the last turn when the script runs out, escape tool-call arguments, and behave the same on Kotlin and Swift.
- **Documentation**: Builder examples now use `withChatCompletion`, `withEmbeddings`, and `withPlugin`.
- **iOS AFC streaming**: `executeStreaming` uses true `runCompletionStreaming` + `ToolCallChunkAssembler` (Android parity).
- **iOS plugin schemas**: `enumValues` and `returnDescription` flow from plugin metadata into `ToolDefinition`.
- **Default streaming adapter**: `runCompletionStreaming` fallback preserves metadata, tool-call chunks, and usage.
- Refactored `AutoFunctionCalling` to handle streaming tool calls using the new assembler.
- Standardized `ExecutionSettings` to include `enableThinking` and `constrainedDecoding`.
- `ChatHistory` tool-call metadata key is now camelCase `toolCalls` (`MetadataKeys.TOOL_CALLS`), aligned with other metadata keys; LiteRT wire JSON still uses `tool_calls` (`JsonKeys`).

### Fixed
- **Demo apps**: Streaming chat bubbles now show tool timelines; iOS shows image thumbnails; audio attach + embedding demo on Info tab.
- Fixed streaming tool-call logic where partial arguments were not being concatenated correctly.
- Fixed `ChatMessage` role for tool results to correctly use the `tool` role.
- Fixed Swift multi-line string literal errors in `ChatHistory.swift`.

### Removed
- Deprecated compatibility layers for older Core DTOs.
