package com.cortexswarm.cortexkernel.connectors

// Re-export Core AI types for ergonomic SDK-layer imports.
// These are the Gluecodium-generated types from CortexKernelCore.
// Downstream code may import from either the Core package directly
// or from com.cortexswarm.cortexkernel.connectors.

typealias ChatMessage = com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatMessage
typealias ChatRole = com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatRole
typealias ContentPart = com.cortexswarm.com.cortexswarm.cortexkernel.core.ContentPart
typealias ContentPartType = com.cortexswarm.com.cortexswarm.cortexkernel.core.ContentPartType
typealias ExecutionSettings = com.cortexswarm.com.cortexswarm.cortexkernel.core.ExecutionSettings
typealias FinishReason = com.cortexswarm.com.cortexswarm.cortexkernel.core.FinishReason
typealias InferenceResult = com.cortexswarm.com.cortexswarm.cortexkernel.core.InferenceResult
typealias ModelInfo = com.cortexswarm.com.cortexswarm.cortexkernel.core.ModelInfo
typealias StreamChunk = com.cortexswarm.com.cortexswarm.cortexkernel.core.StreamChunk
typealias TokenUsage = com.cortexswarm.com.cortexswarm.cortexkernel.core.TokenUsage
typealias ToolCall = com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolCall
typealias ToolDefinition = com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolDefinition
typealias ToolParameter = com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolParameter
typealias ToolParameterType = com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolParameterType
typealias ToolResult = com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolResult

// Advanced Core types — surfaced for future connector and constraint use.
typealias ToolCallChunk = com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolCallChunk
typealias ToolChoice = com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolChoice
typealias ToolChoiceMode = com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolChoiceMode
typealias ConstrainedDecoding = com.cortexswarm.com.cortexswarm.cortexkernel.core.ConstrainedDecoding
typealias ConstraintType = com.cortexswarm.com.cortexswarm.cortexkernel.core.ConstraintType
typealias ImageDetail = com.cortexswarm.com.cortexswarm.cortexkernel.core.ImageDetail
typealias StreamingCapability = com.cortexswarm.com.cortexswarm.cortexkernel.core.StreamingCapability

// Core connector interfaces — register these on KernelBuilder; implementations come from Core modules.
typealias ChatCompletionConnector = com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatCompletionConnector
typealias EmbeddingConnector = com.cortexswarm.com.cortexswarm.cortexkernel.core.EmbeddingConnector
typealias StreamingListener = com.cortexswarm.com.cortexswarm.cortexkernel.core.StreamingListener
