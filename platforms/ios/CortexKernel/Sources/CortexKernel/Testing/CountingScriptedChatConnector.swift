import CortexKernelCore

/// Scripted connector that tracks how many blocking vs streaming calls were made.
public final class CountingScriptedChatConnector: ChatCompletionConnector, @unchecked Sendable {
    private let turns: [InferenceResult]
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
        return turns.first ?? makeInferenceResult(text: "")
    }

    public func runCompletionStreaming(
        history: [ChatMessage],
        settings: ExecutionSettings,
        listener: any StreamingListener
    ) {
        let turnIndex = streamingCallCount
        streamingCallCount += 1
        let result = turns[min(turnIndex, turns.count - 1)]

        var idx: Int32 = 0
        if !result.text.isEmpty {
            listener.onChunk(chunk: StreamingChunk(text: result.text, index: idx, metadata: result.metadata))
            idx += 1
        }
        for (i, call) in result.toolCalls.enumerated() {
            let argsJson = call.arguments.map { "\"\($0.key)\":\"\($0.value)\"" }.joined(separator: ",")
            let delta = argsJson.isEmpty ? "{}" : "{\(argsJson)}"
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
        listener.onComplete(usage: nil)
    }

    public func fetchModelId() -> String { "counting" }
}
