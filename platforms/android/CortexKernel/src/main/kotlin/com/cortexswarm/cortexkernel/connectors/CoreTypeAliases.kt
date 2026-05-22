package com.cortexswarm.cortexkernel.connectors

// Re-export Core AI types for ergonomic SDK-layer imports.
// These are the Gluecodium-generated types from CortexKernelCore.
// Downstream code may import from either the Core package directly
// or from com.cortexswarm.cortexkernel.connectors.

typealias ChatMessage = com.cortexswarm.cortexkernel.core.ai.ChatMessage
typealias ChatRole = com.cortexswarm.cortexkernel.core.ai.ChatRole
typealias ContentPart = com.cortexswarm.cortexkernel.core.ai.ContentPart
typealias ContentPartType = com.cortexswarm.cortexkernel.core.ai.ContentPartType
typealias ExecutionSettings = com.cortexswarm.cortexkernel.core.ai.ExecutionSettings
typealias FinishReason = com.cortexswarm.cortexkernel.core.ai.FinishReason
typealias InferenceResult = com.cortexswarm.cortexkernel.core.ai.InferenceResult
typealias ModelInfo = com.cortexswarm.cortexkernel.core.ai.ModelInfo
typealias StreamChunk = com.cortexswarm.cortexkernel.core.ai.StreamingChunk
typealias TokenUsage = com.cortexswarm.cortexkernel.core.ai.TokenUsage
typealias ToolCall = com.cortexswarm.cortexkernel.core.ai.ToolCall
typealias ToolDefinition = com.cortexswarm.cortexkernel.core.ai.ToolDefinition
typealias ToolParameter = com.cortexswarm.cortexkernel.core.ai.ToolParameter
typealias ToolParameterType = com.cortexswarm.cortexkernel.core.ai.ToolParameterType
typealias ToolResult = com.cortexswarm.cortexkernel.core.ai.ToolResult

// Advanced Core types — surfaced for future connector and constraint use.
typealias ToolCallChunk = com.cortexswarm.cortexkernel.core.ai.ToolCallChunk
typealias ToolChoice = com.cortexswarm.cortexkernel.core.ai.ToolChoice
typealias ToolChoiceMode = com.cortexswarm.cortexkernel.core.ai.ToolChoiceMode
typealias ConstrainedDecoding = com.cortexswarm.cortexkernel.core.ai.ConstrainedDecoding
typealias ConstraintType = com.cortexswarm.cortexkernel.core.ai.ConstraintType
typealias StreamingCapability = com.cortexswarm.cortexkernel.core.ai.StreamingCapability

typealias MetadataKeys = com.cortexswarm.cortexkernel.core.ai.MetadataKeys
typealias MetadataValues = com.cortexswarm.cortexkernel.core.ai.MetadataValues

// Core connector interfaces — register these on KernelBuilder; implementations come from Core modules.
typealias ChatCompletionConnector = com.cortexswarm.cortexkernel.core.ai.ChatCompletionConnector
typealias EmbeddingConnector = com.cortexswarm.cortexkernel.core.ai.EmbeddingGenerationConnector
typealias MemoryStore = com.cortexswarm.cortexkernel.core.memory.MemoryStore
typealias StreamingListener = com.cortexswarm.cortexkernel.core.ai.StreamingCallback
