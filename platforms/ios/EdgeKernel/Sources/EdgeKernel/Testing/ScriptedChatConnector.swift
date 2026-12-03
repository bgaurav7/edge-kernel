import Foundation
import EdgeKernelCore

/// Returns each scripted ``InferenceResult`` in order for blocking and streaming completion.
public final class ScriptedChatConnector: ChatCompletionConnector, @unchecked Sendable {
    private let turns: [InferenceResult]
    private var index = 0
    public private(set) var callCount = 0
    public private(set) var capturedSettings: [ExecutionSettings] = []

    public init(_ turns: InferenceResult...) {
        self.turns = turns
    }

    public func runCompletion(
        history: [ChatMessage],
        settings: ExecutionSettings
    ) -> InferenceResult {
        capturedSettings.append(settings)
        callCount += 1
        guard let result = nextResult() else {
            return makeInferenceResult(text: "")
        }
        return result
    }

    public func runCompletionStreaming(
        history: [ChatMessage],
        settings: ExecutionSettings,
        listener: any StreamingListener
    ) {
        capturedSettings.append(settings)
        callCount += 1
        guard let result = nextResult() else {
            listener.onChunk(chunk: StreamingChunk(text: "", index: 0, finishReason: .stop, metadata: [:]))
            listener.onComplete(usage: nil)
            return
        }
        emitStreamingResult(result, listener: listener)
    }

    private func nextResult() -> InferenceResult? {
        guard !turns.isEmpty else { return nil }
        let result = turns[min(index, turns.count - 1)]
        index += 1
        return result
    }

    public func fetchModelId() -> String { "scripted" }
}

private func emitStreamingResult(_ result: InferenceResult, listener: any StreamingListener) {
    var chunkIndex: Int32 = 0
    if !result.text.isEmpty {
        listener.onChunk(chunk: StreamingChunk(text: result.text, index: chunkIndex, metadata: result.metadata))
        chunkIndex += 1
    }
    for (i, call) in result.toolCalls.enumerated() {
        let delta = scriptedToolCallArgumentsJson(call.arguments)
        var chunk = StreamingChunk(text: "", index: chunkIndex, metadata: [:])
        chunk.toolCallChunk = ToolCallChunk(
            index: Int32(i),
            id: call.id,
            name: call.name,
            argumentsDelta: delta
        )
        listener.onChunk(chunk: chunk)
        chunkIndex += 1
    }
    let finish: FinishReason = result.toolCalls.isEmpty ? result.finishReason : .toolCall
    listener.onChunk(chunk: StreamingChunk(text: "", index: chunkIndex, finishReason: finish, metadata: result.metadata))
    listener.onComplete(usage: result.usage)
}

private func scriptedToolCallArgumentsJson(_ arguments: [String: String]) -> String {
    guard !arguments.isEmpty else { return "{}" }
    guard let data = try? JSONSerialization.data(withJSONObject: arguments, options: [.sortedKeys]),
        let json = String(data: data, encoding: .utf8)
    else {
        return "{}"
    }
    return json
}
