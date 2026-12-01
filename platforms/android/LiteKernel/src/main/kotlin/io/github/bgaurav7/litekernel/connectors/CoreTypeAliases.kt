package io.github.bgaurav7.litekernel.connectors

// Re-export Core AI types for ergonomic SDK-layer imports.
// These are the Gluecodium-generated types from LiteKernelCore.
// Downstream code may import from either the Core package directly
// or from io.github.bgaurav7.litekernel.connectors.

typealias ChatMessage = io.github.bgaurav7.litekernel.core.ai.ChatMessage
typealias ChatRole = io.github.bgaurav7.litekernel.core.ai.ChatRole
typealias ContentPart = io.github.bgaurav7.litekernel.core.ai.ContentPart
typealias ContentPartType = io.github.bgaurav7.litekernel.core.ai.ContentPartType
typealias ExecutionSettings = io.github.bgaurav7.litekernel.core.ai.ExecutionSettings
typealias FinishReason = io.github.bgaurav7.litekernel.core.ai.FinishReason
typealias InferenceResult = io.github.bgaurav7.litekernel.core.ai.InferenceResult
typealias ModelInfo = io.github.bgaurav7.litekernel.core.ai.ModelInfo
typealias StreamChunk = io.github.bgaurav7.litekernel.core.ai.StreamingChunk
typealias TokenUsage = io.github.bgaurav7.litekernel.core.ai.TokenUsage
typealias ToolCall = io.github.bgaurav7.litekernel.core.ai.ToolCall
typealias ToolDefinition = io.github.bgaurav7.litekernel.core.ai.ToolDefinition
typealias ToolParameter = io.github.bgaurav7.litekernel.core.ai.ToolParameter
typealias ToolParameterType = io.github.bgaurav7.litekernel.core.ai.ToolParameterType
typealias ToolResult = io.github.bgaurav7.litekernel.core.ai.ToolResult

// Advanced Core types — surfaced for future connector and constraint use.
typealias ToolCallChunk = io.github.bgaurav7.litekernel.core.ai.ToolCallChunk
typealias ToolChoice = io.github.bgaurav7.litekernel.core.ai.ToolChoice
typealias ToolChoiceMode = io.github.bgaurav7.litekernel.core.ai.ToolChoiceMode
typealias ConstrainedDecoding = io.github.bgaurav7.litekernel.core.ai.ConstrainedDecoding
typealias ConstraintType = io.github.bgaurav7.litekernel.core.ai.ConstraintType
typealias StreamingCapability = io.github.bgaurav7.litekernel.core.ai.StreamingCapability

typealias MetadataKeys = io.github.bgaurav7.litekernel.core.ai.MetadataKeys
typealias MetadataValues = io.github.bgaurav7.litekernel.core.ai.MetadataValues

// Core connector interfaces — register these on KernelBuilder; implementations come from Core modules.
typealias ChatCompletionConnector = io.github.bgaurav7.litekernel.core.ai.ChatCompletionConnector
typealias EmbeddingConnector = io.github.bgaurav7.litekernel.core.ai.EmbeddingGenerationConnector
typealias MemoryStore = io.github.bgaurav7.litekernel.core.memory.MemoryStore
typealias StreamingListener = io.github.bgaurav7.litekernel.core.ai.StreamingCallback
