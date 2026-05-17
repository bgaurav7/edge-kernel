# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added
- **Multimodal Support**: Added `addUserImage` and `addUserAudio` to `ChatHistory` for vision and audio capabilities.
- **Streaming Tool-Call Assembly**: Introduced `ToolCallChunkAssembler` to correctly merge partial tool-call tokens during streaming.
- **Structured Output APIs**: Added `invokeJson`, `invokeWithSchema`, and `invokeWithRegex` to `ChatCompletionAgent` for constrained decoding.
- **Capability-Aware Validation**: Added `validateCapabilities()` to `ChatCompletionAgent` to verify model features (Vision/Audio) before execution.
- **Enriched Plugin Schemas**: `ToolDefinition` now supports `enumValues` and `returnDescription`, populated from plugin metadata.
- **Embedding Generation**: Added `generateEmbedding` and `generateEmbeddings` to `CortexKernel` for vector search use cases.
- **KernelBuilder Extensions**: Added `withEmbeddings` to `KernelBuilder` for easy registration of embedding connectors.

### Changed
- Refactored `AutoFunctionCalling` to handle streaming tool calls using the new assembler.
- Standardized `ExecutionSettings` to include `enableThinking` and `constrainedDecoding`.
- Updated `ChatHistory` to persist tool calls in assistant messages via metadata (`__tool_calls`).

### Fixed
- Fixed streaming tool-call logic where partial arguments were not being concatenated correctly.
- Fixed `ChatMessage` role for tool results to correctly use the `tool` role.
- Fixed Swift multi-line string literal errors in `ChatHistory.swift`.

### Removed
- Deprecated compatibility layers for older Core DTOs.
