@preconcurrency import CortexKernelCore

// MARK: - ExecutionSettings factory

/// Ergonomic factory for `CortexKernelCore.ExecutionSettings` with SDK-friendly defaults.
///
/// Accepts the optional `Double`-typed parameters used in the legacy CortexKernel API and
/// maps them to the Core `Float` / `Int32` fields, filling in sensible defaults.
public func makeExecutionSettings(
    temperature: Double = 0.0,
    maxTokens: Int? = nil,
    topP: Double = 1.0,
    tools: [ToolDefinition] = [],
    toolChoice: ToolChoice? = nil,
    constrainedDecoding: ConstrainedDecoding? = nil,
    enableThinking: Bool = false,
    stopSequences: [String] = [],
    candidateCount: Int = 1
) -> ExecutionSettings {
    var s = ExecutionSettings(
        temperature: Float(temperature),
        maxTokens: Int32(maxTokens ?? 0),
        topP: Float(topP),
        stopSequences: stopSequences,
        candidateCount: Int32(candidateCount),
        tools: tools,
        enableThinking: enableThinking
    )
    s.toolChoice = toolChoice
    s.constrainedDecoding = constrainedDecoding
    return s
}

// MARK: - ConstrainedDecoding factory

public extension ConstrainedDecoding {
    /// Convenience factory for JSON-mode constrained decoding.
    static func json() -> ConstrainedDecoding {
        ConstrainedDecoding(type: .jsonSchema, constraint: "{}")
    }

    /// Convenience factory for JSON Schema-constrained decoding.
    static func schema(_ jsonSchema: String) -> ConstrainedDecoding {
        ConstrainedDecoding(type: .jsonSchema, constraint: jsonSchema)
    }

    /// Convenience factory for Regex-constrained decoding.
    static func regex(_ pattern: String) -> ConstrainedDecoding {
        ConstrainedDecoding(type: .regex, constraint: pattern)
    }
}

// MARK: - ToolChoice factory

public extension ToolChoice {
    /// Convenience factory for AUTO tool selection.
    static func auto() -> ToolChoice {
        ToolChoice(mode: .auto, forcedToolName: nil)
    }

    /// Convenience factory for NONE tool selection.
    static func none() -> ToolChoice {
        ToolChoice(mode: .none, forcedToolName: nil)
    }

    /// Convenience factory for REQUIRED tool selection forcing a specific tool.
    static func tool(_ name: String) -> ToolChoice {
        ToolChoice(mode: .required, forcedToolName: name)
    }
}

// MARK: - InferenceResult factory

/// Ergonomic factory for `CortexKernelCore.InferenceResult` with SDK-friendly defaults.
///
/// Infers `finishReason` from the presence of `toolCalls` when not specified.
/// `thinkingContent` is stored in `metadata["thinking"]` as per the Core convention.
public func makeInferenceResult(
    text: String = "",
    finishReason: FinishReason? = nil,
    toolCalls: [ToolCall] = [],
    usage: TokenUsage? = nil,
    metadata: [String: String] = [:],
    thinkingContent: String? = nil
) -> InferenceResult {
    let effectiveFinishReason = finishReason
        ?? (toolCalls.isEmpty ? .stop : .toolCall)
    var effectiveMetadata = metadata
    if let thinking = thinkingContent {
        effectiveMetadata["thinking"] = thinking
    }
    return InferenceResult(
        text: text,
        finishReason: effectiveFinishReason,
        usage: usage,
        toolCalls: toolCalls,
        metadata: effectiveMetadata
    )
}

// MARK: - InferenceResult extensions

public extension InferenceResult {
    /// True when the model requested function invocations instead of a text reply.
    var hasToolCalls: Bool { !toolCalls.isEmpty }

    /// True when the result is a final text reply (no tool calls).
    var isTextResponse: Bool { !hasToolCalls }

    /// Chain-of-thought reasoning stored in `metadata["thinking"]`.
    var thinkingContent: String? { metadata["thinking"] }
}

// MARK: - StreamChunk extensions

public extension StreamChunk {
    /// True when this is the final chunk in a streaming response.
    var isFinal: Bool { finishReason != nil }

    /// Convenience alias for `text` matching the legacy `textDelta` name.
    var textDelta: String { text }
}

// MARK: - TokenUsage helpers

public extension TokenUsage {
    /// Accumulates two token-usage values by summing all counts.
    static func + (lhs: TokenUsage, rhs: TokenUsage) -> TokenUsage {
        TokenUsage(
            promptTokens: lhs.promptTokens + rhs.promptTokens,
            completionTokens: lhs.completionTokens + rhs.completionTokens,
            totalTokens: lhs.totalTokens + rhs.totalTokens
        )
    }
}

// MARK: - ChatMessage factory

/// Ergonomic factory for `CortexKernelCore.ChatMessage` with SDK-friendly defaults.
public func makeChatMessage(
    role: ChatRole,
    text: String = "",
    toolResults: [ToolResult] = [],
    metadata: [String: String] = [:],
    thinkingContent: String? = nil
) -> ChatMessage {
    ChatMessage(
        role: role,
        text: text,
        toolResults: toolResults,
        metadata: metadata,
        thinkingContent: thinkingContent
    )
}

public extension ChatMessage {
    /// Ergonomic initializer with SDK-friendly defaults.
    init(
        role: ChatRole,
        text: String = "",
        toolResults: [ToolResult] = [],
        metadata: [String: String] = [:],
        thinkingContent: String? = nil
    ) {
        let parts: [ContentPart] = text.isEmpty ? [] : [.text(text)]
        var effectiveMetadata = metadata
        if let thinking = thinkingContent {
            effectiveMetadata["thinking"] = thinking
        }
        self.init(
            role: role,
            parts: parts,
            toolResults: toolResults,
            metadata: effectiveMetadata
        )
    }
}

// MARK: - ChatMessage helpers

public extension ChatMessage {
    /// Extracts text from the first `ContentPart` of type `.text`.
    var textContent: String {
        parts.first(where: { $0.type == .text })?.text ?? ""
    }
}

// MARK: - ContentPart factory

public extension ContentPart {
    /// Creates a plain-text `ContentPart`.
    static func text(_ string: String) -> ContentPart {
        ContentPart(type: .text, text: string, metadata: [:])
    }
}
