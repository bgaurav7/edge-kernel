// Re-export LiteKernelCore types for ergonomic SDK-layer imports.
// Downstream code may import LiteKernelCore directly or use these aliases.

import LiteKernelCoreKit

public typealias ChatMessage = LiteKernelCore.ChatMessage
public typealias ChatRole = LiteKernelCore.ChatRole
public typealias ContentPart = LiteKernelCore.ContentPart
public typealias ContentPartType = LiteKernelCore.ContentPartType
public typealias ExecutionSettings = LiteKernelCore.ExecutionSettings
public typealias FinishReason = LiteKernelCore.FinishReason
public typealias InferenceResult = LiteKernelCore.InferenceResult
public typealias ModelInfo = LiteKernelCore.ModelInfo
public typealias StreamingChunk = LiteKernelCore.StreamingChunk
public typealias TokenUsage = LiteKernelCore.TokenUsage
public typealias ToolCall = LiteKernelCore.ToolCall
public typealias ToolDefinition = LiteKernelCore.ToolDefinition
public typealias ToolParameter = LiteKernelCore.ToolParameter
public typealias ToolParameterType = LiteKernelCore.ToolParameterType
public typealias ToolResult = LiteKernelCore.ToolResult

public typealias ToolCallChunk = LiteKernelCore.ToolCallChunk
public typealias ToolChoice = LiteKernelCore.ToolChoice
public typealias ToolChoiceMode = LiteKernelCore.ToolChoiceMode
public typealias ConstrainedDecoding = LiteKernelCore.ConstrainedDecoding
public typealias ConstraintType = LiteKernelCore.ConstraintType
public typealias StreamingCapability = LiteKernelCore.StreamingCapability

public typealias ChatCompletionConnector = LiteKernelCore.ChatCompletionConnector
public typealias MemoryStore = LiteKernelCore.MemoryStore

/// SDK name for core `StreamingCallback`.
public typealias StreamingListener = LiteKernelCore.StreamingCallback

/// SDK name for core `EmbeddingGenerationConnector`.
public typealias EmbeddingConnector = LiteKernelCore.EmbeddingGenerationConnector
