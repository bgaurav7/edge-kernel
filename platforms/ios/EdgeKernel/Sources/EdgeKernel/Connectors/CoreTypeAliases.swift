// Re-export EdgeKernelCore types for ergonomic SDK-layer imports.
// Downstream code may import EdgeKernelCore directly or use these aliases.

import EdgeKernelCoreKit

public typealias ChatMessage = EdgeKernelCore.ChatMessage
public typealias ChatRole = EdgeKernelCore.ChatRole
public typealias ContentPart = EdgeKernelCore.ContentPart
public typealias ContentPartType = EdgeKernelCore.ContentPartType
public typealias ExecutionSettings = EdgeKernelCore.ExecutionSettings
public typealias FinishReason = EdgeKernelCore.FinishReason
public typealias InferenceResult = EdgeKernelCore.InferenceResult
public typealias ModelInfo = EdgeKernelCore.ModelInfo
public typealias StreamingChunk = EdgeKernelCore.StreamingChunk
public typealias TokenUsage = EdgeKernelCore.TokenUsage
public typealias ToolCall = EdgeKernelCore.ToolCall
public typealias ToolDefinition = EdgeKernelCore.ToolDefinition
public typealias ToolParameter = EdgeKernelCore.ToolParameter
public typealias ToolParameterType = EdgeKernelCore.ToolParameterType
public typealias ToolResult = EdgeKernelCore.ToolResult

public typealias ToolCallChunk = EdgeKernelCore.ToolCallChunk
public typealias ToolChoice = EdgeKernelCore.ToolChoice
public typealias ToolChoiceMode = EdgeKernelCore.ToolChoiceMode
public typealias ConstrainedDecoding = EdgeKernelCore.ConstrainedDecoding
public typealias ConstraintType = EdgeKernelCore.ConstraintType
public typealias StreamingCapability = EdgeKernelCore.StreamingCapability

public typealias ChatCompletionConnector = EdgeKernelCore.ChatCompletionConnector
public typealias MemoryStore = EdgeKernelCore.MemoryStore

/// SDK name for core `StreamingCallback`.
public typealias StreamingListener = EdgeKernelCore.StreamingCallback

/// SDK name for core `EmbeddingGenerationConnector`.
public typealias EmbeddingConnector = EdgeKernelCore.EmbeddingGenerationConnector
