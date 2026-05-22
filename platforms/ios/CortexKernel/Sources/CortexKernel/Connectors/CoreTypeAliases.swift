// Re-export CortexKernelCore types for ergonomic SDK-layer imports.
// Downstream code may import CortexKernelCore directly or use these aliases.

import CortexKernelCore

public typealias ChatMessage = CortexKernelCore.ChatMessage
public typealias ChatRole = CortexKernelCore.ChatRole
public typealias ContentPart = CortexKernelCore.ContentPart
public typealias ContentPartType = CortexKernelCore.ContentPartType
public typealias ExecutionSettings = CortexKernelCore.ExecutionSettings
public typealias FinishReason = CortexKernelCore.FinishReason
public typealias InferenceResult = CortexKernelCore.InferenceResult
public typealias ModelInfo = CortexKernelCore.ModelInfo
public typealias StreamingChunk = CortexKernelCore.StreamingChunk
public typealias TokenUsage = CortexKernelCore.TokenUsage
public typealias ToolCall = CortexKernelCore.ToolCall
public typealias ToolDefinition = CortexKernelCore.ToolDefinition
public typealias ToolParameter = CortexKernelCore.ToolParameter
public typealias ToolParameterType = CortexKernelCore.ToolParameterType
public typealias ToolResult = CortexKernelCore.ToolResult

public typealias ToolCallChunk = CortexKernelCore.ToolCallChunk
public typealias ToolChoice = CortexKernelCore.ToolChoice
public typealias ToolChoiceMode = CortexKernelCore.ToolChoiceMode
public typealias ConstrainedDecoding = CortexKernelCore.ConstrainedDecoding
public typealias ConstraintType = CortexKernelCore.ConstraintType
public typealias StreamingCapability = CortexKernelCore.StreamingCapability

public typealias ChatCompletionConnector = CortexKernelCore.ChatCompletionConnector
public typealias MemoryStore = CortexKernelCore.MemoryStore

/// SDK name for core `StreamingCallback`.
public typealias StreamingListener = CortexKernelCore.StreamingCallback

/// SDK name for core `EmbeddingGenerationConnector`.
public typealias EmbeddingConnector = CortexKernelCore.EmbeddingGenerationConnector
