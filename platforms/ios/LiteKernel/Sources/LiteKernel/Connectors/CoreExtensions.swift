import Foundation
import LiteKernelCoreKit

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
    if let thinkingContent { meta[MetadataKeys.thinking] = thinkingContent }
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
        metadata[MetadataKeys.thinking]
    }
}

extension StreamingChunk {
    public var textContent: String { text }

    public var isFinal: Bool { finishReason != nil }

    public var textDelta: String { text }

    public var thinkingDelta: String? {
        metadata[MetadataKeys.thinkingDelta]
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

    public func toStreamingMetadata() -> [String: String] {
        [
            StreamingMetadataKeys.usagePrompt: String(promptTokens),
            StreamingMetadataKeys.usageCompletion: String(completionTokens),
            StreamingMetadataKeys.usageTotal: String(totalTokens),
        ]
    }
}

public enum StreamingMetadataKeys {
    public static let usagePrompt = MetadataKeys.usagePrompt
    public static let usageCompletion = MetadataKeys.usageCompletion
    public static let usageTotal = MetadataKeys.usageTotal
}

extension Dictionary where Key == String, Value == String {
    public func usageFromStreamingMetadata() -> TokenUsage? {
        guard let prompt = Int32(self[StreamingMetadataKeys.usagePrompt] ?? ""),
              let completion = Int32(self[StreamingMetadataKeys.usageCompletion] ?? ""),
              let total = Int32(self[StreamingMetadataKeys.usageTotal] ?? "") else {
            return nil
        }
        return TokenUsage(promptTokens: prompt, completionTokens: completion, totalTokens: total)
    }
}

public func assembleInferenceResult(
    text: String,
    toolCalls: [ToolCall],
    finishReason: FinishReason,
    metadata: [String: String] = [:],
    usage: TokenUsage? = nil
) -> InferenceResult {
    let resolvedUsage = usage ?? metadata.usageFromStreamingMetadata()
    let filteredMeta = metadata.filter { !$0.key.hasPrefix("usage.") }
    return makeInferenceResult(
        text: text,
        finishReason: finishReason,
        toolCalls: toolCalls,
        usage: resolvedUsage,
        metadata: filteredMeta
    )
}

func toolCallArgumentsJson(_ arguments: [String: String]) -> String {
    guard !arguments.isEmpty else { return "{}" }
    let body = arguments.map { "\"\($0.key)\":\"\($0.value)\"" }.joined(separator: ",")
    return "{\(body)}"
}

func inferenceResultToStreamingChunks(_ result: InferenceResult) -> [StreamingChunk] {
    var chunks: [StreamingChunk] = []
    var index: Int32 = 0
    if !result.text.isEmpty {
        chunks.append(StreamingChunk(text: result.text, index: index, metadata: result.metadata))
        index += 1
    }
    for (i, call) in result.toolCalls.enumerated() {
        var chunk = StreamingChunk(text: "", index: index, metadata: [:])
        chunk.toolCallChunk = ToolCallChunk(
            index: Int32(i),
            id: call.id,
            name: call.name,
            argumentsDelta: toolCallArgumentsJson(call.arguments)
        )
        chunks.append(chunk)
        index += 1
    }
    var finalMeta = result.metadata
    if let usage = result.usage {
        for (k, v) in usage.toStreamingMetadata() { finalMeta[k] = v }
    }
    chunks.append(StreamingChunk(text: "", index: index, finishReason: result.finishReason, metadata: finalMeta))
    return chunks
}
