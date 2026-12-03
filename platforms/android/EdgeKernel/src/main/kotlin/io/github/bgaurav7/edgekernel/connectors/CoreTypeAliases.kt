package io.github.bgaurav7.edgekernel.connectors

// Re-export Core AI types for ergonomic SDK-layer imports.
// These are the Gluecodium-generated types from EdgeKernelCore.
// Downstream code may import from either the Core package directly
// or from io.github.bgaurav7.edgekernel.connectors.

typealias ChatMessage = io.github.bgaurav7.edgekernel.core.ai.ChatMessage
typealias ChatRole = io.github.bgaurav7.edgekernel.core.ai.ChatRole
typealias ContentPart = io.github.bgaurav7.edgekernel.core.ai.ContentPart
typealias ContentPartType = io.github.bgaurav7.edgekernel.core.ai.ContentPartType
typealias ExecutionSettings = io.github.bgaurav7.edgekernel.core.ai.ExecutionSettings
typealias FinishReason = io.github.bgaurav7.edgekernel.core.ai.FinishReason
typealias InferenceResult = io.github.bgaurav7.edgekernel.core.ai.InferenceResult
typealias ModelInfo = io.github.bgaurav7.edgekernel.core.ai.ModelInfo
typealias StreamChunk = io.github.bgaurav7.edgekernel.core.ai.StreamingChunk
typealias TokenUsage = io.github.bgaurav7.edgekernel.core.ai.TokenUsage
typealias ToolCall = io.github.bgaurav7.edgekernel.core.ai.ToolCall
typealias ToolDefinition = io.github.bgaurav7.edgekernel.core.ai.ToolDefinition
typealias ToolParameter = io.github.bgaurav7.edgekernel.core.ai.ToolParameter
typealias ToolParameterType = io.github.bgaurav7.edgekernel.core.ai.ToolParameterType
typealias ToolResult = io.github.bgaurav7.edgekernel.core.ai.ToolResult

// Advanced Core types — surfaced for future connector and constraint use.
typealias ToolCallChunk = io.github.bgaurav7.edgekernel.core.ai.ToolCallChunk
typealias ToolChoice = io.github.bgaurav7.edgekernel.core.ai.ToolChoice
typealias ToolChoiceMode = io.github.bgaurav7.edgekernel.core.ai.ToolChoiceMode
typealias ConstrainedDecoding = io.github.bgaurav7.edgekernel.core.ai.ConstrainedDecoding
typealias ConstraintType = io.github.bgaurav7.edgekernel.core.ai.ConstraintType
typealias StreamingCapability = io.github.bgaurav7.edgekernel.core.ai.StreamingCapability

typealias MetadataKeys = io.github.bgaurav7.edgekernel.core.ai.MetadataKeys
typealias MetadataValues = io.github.bgaurav7.edgekernel.core.ai.MetadataValues

// Core connector interfaces — register these on KernelBuilder; implementations come from Core modules.
typealias ChatCompletionConnector = io.github.bgaurav7.edgekernel.core.ai.ChatCompletionConnector
typealias EmbeddingConnector = io.github.bgaurav7.edgekernel.core.ai.EmbeddingGenerationConnector
typealias MemoryStore = io.github.bgaurav7.edgekernel.core.memory.MemoryStore
typealias StreamingListener = io.github.bgaurav7.edgekernel.core.ai.StreamingCallback
