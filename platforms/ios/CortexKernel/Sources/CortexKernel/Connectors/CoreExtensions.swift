import Foundation
import CortexKernelCore

public enum CoreExtensions {
    public static func jsonDecoding() -> ConstrainedDecoding {
        ConstrainedDecoding(type: .jsonSchema, constraint: "{}")
    }

    public static func schemaDecoding(_ schema: String) -> ConstrainedDecoding {
        ConstrainedDecoding(type: .jsonSchema, constraint: schema)
    }

    public static func regexDecoding(_ pattern: String) -> ConstrainedDecoding {
        ConstrainedDecoding(type: .regex, constraint: pattern)
    }
}

extension ConstrainedDecoding {
    public static func json() -> ConstrainedDecoding {
        ConstrainedDecoding(type: .jsonSchema, constraint: "{}")
    }

    public static func jsonSchema(_ schema: String) -> ConstrainedDecoding {
        ConstrainedDecoding(type: .jsonSchema, constraint: schema)
    }

    public static func regex(_ pattern: String) -> ConstrainedDecoding {
        ConstrainedDecoding(type: .regex, constraint: pattern)
    }
}

extension ToolChoice {
    public static func tool(_ name: String) -> ToolChoice {
        ToolChoice(mode: .required, forcedToolName: name)
    }

    public static var auto: ToolChoice {
        ToolChoice(mode: .auto, forcedToolName: nil)
    }

    public static var none: ToolChoice {
        ToolChoice(mode: .none, forcedToolName: nil)
    }
}

public func makeExecutionSettings(
    temperature: Float = 0.7,
    maxTokens: Int32 = 1000,
    topP: Float = 1.0,
    toolChoice: ToolChoice? = nil,
    constrainedDecoding: ConstrainedDecoding? = nil,
    enableThinking: Bool = false,
    stopSequences: [String] = [],
    candidateCount: Int32 = 1
) -> ExecutionSettings {
    var settings = ExecutionSettings(
        temperature: temperature,
        maxTokens: maxTokens,
        topP: topP,
        stopSequences: stopSequences,
        candidateCount: candidateCount,
        tools: [],
        enableThinking: enableThinking
    )
    settings.toolChoice = toolChoice
    settings.constrainedDecoding = constrainedDecoding
    return settings
}

public func makeInferenceResult(
    text: String = "",
    finishReason: FinishReason = .stop,
    toolCalls: [ToolCall] = [],
    usage: TokenUsage? = nil,
    thinkingContent: String? = nil,
    metadata: [String: String] = [:]
) -> InferenceResult {
    var meta = metadata
    if let thinkingContent { meta["thinking"] = thinkingContent }
    var result = InferenceResult(
        text: text,
        finishReason: finishReason,
        toolCalls: toolCalls,
        metadata: meta
    )
    result.usage = usage
    return result
}

extension ChatMessage {
    public var textContent: String {
        parts
            .filter { $0.type == .text }
            .compactMap(\.text)
            .joined()
    }
}

extension InferenceResult {
    public var textContent: String { text }

    public var thinkingContent: String? {
        metadata["thinking"]
    }
}

extension StreamChunk {
    public var textContent: String { text }

    public var isFinal: Bool { finishReason != nil }

    public var textDelta: String { text }

    public var thinkingDelta: String? {
        metadata["thinking_delta"]
    }
}

extension TokenUsage {
    public static func +(lhs: TokenUsage, rhs: TokenUsage) -> TokenUsage {
        TokenUsage(
            promptTokens: lhs.promptTokens + rhs.promptTokens,
            completionTokens: lhs.completionTokens + rhs.completionTokens,
            totalTokens: lhs.totalTokens + rhs.totalTokens
        )
    }
}
