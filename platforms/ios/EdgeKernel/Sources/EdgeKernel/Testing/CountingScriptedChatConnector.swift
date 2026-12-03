import Foundation
import EdgeKernelCore

/// Scripted connector that tracks how many blocking vs streaming calls were made.
public final class CountingScriptedChatConnector: ChatCompletionConnector, @unchecked Sendable {
    private let turns: [InferenceResult]
    private var index = 0
    public private(set) var completionCallCount = 0
    public private(set) var streamingCallCount = 0

    public init(_ turns: InferenceResult...) {
        self.turns = turns
    }

    public func runCompletion(
        history: [ChatMessage],
        settings: ExecutionSettings
    ) -> InferenceResult {
        completionCallCount += 1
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
        streamingCallCount += 1
        guard let result = nextResult() else {
            listener.onChunk(chunk: StreamingChunk(text: "", index: 0, finishReason: .stop, metadata: [:]))
            listener.onComplete(usage: nil)
            return
        }

        var idx: Int32 = 0
        if !result.text.isEmpty {
            listener.onChunk(chunk: StreamingChunk(text: result.text, index: idx, metadata: result.metadata))
            idx += 1
        }
        for (i, call) in result.toolCalls.enumerated() {
            let delta = countingToolCallArgumentsJson(call.arguments)
            var chunk = StreamingChunk(text: "", index: idx, metadata: [:])
            chunk.toolCallChunk = ToolCallChunk(
                index: Int32(i),
                id: call.id,
                name: call.name,
                argumentsDelta: delta
            )
            listener.onChunk(chunk: chunk)
            idx += 1
        }

        let finish: FinishReason = result.toolCalls.isEmpty ? result.finishReason : .toolCall
        listener.onChunk(chunk: StreamingChunk(text: "", index: idx, finishReason: finish, metadata: result.metadata))
        listener.onComplete(usage: result.usage)
    }

    private func nextResult() -> InferenceResult? {
        guard !turns.isEmpty else { return nil }
        let result = turns[min(index, turns.count - 1)]
        index += 1
        return result
    }

    public func fetchModelId() -> String { "counting" }
}

private func countingToolCallArgumentsJson(_ arguments: [String: String]) -> String {
    guard !arguments.isEmpty else { return "{}" }
    guard let data = try? JSONSerialization.data(withJSONObject: arguments, options: [.sortedKeys]),
        let json = String(data: data, encoding: .utf8)
    else {
        return "{}"
    }
    return json
}
