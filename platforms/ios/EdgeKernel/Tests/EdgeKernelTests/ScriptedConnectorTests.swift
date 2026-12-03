import EdgeKernelCoreKit

import Testing
@testable import EdgeKernel

// MARK: - Recording listener

private final class RecordingListener: StreamingListener, @unchecked Sendable {
    var chunks: [StreamingChunk] = []
    var completeCount = 0
    var lastUsage: TokenUsage?
    var errors: [String] = []

    func onChunk(chunk: StreamingChunk) {
        chunks.append(chunk)
    }

    func onComplete(usage: TokenUsage?) {
        completeCount += 1
        lastUsage = usage
    }

    func onError(message: String) {
        errors.append(message)
    }
}

private func stream(_ connector: ScriptedChatConnector) -> RecordingListener {
    let listener = RecordingListener()
    connector.runCompletionStreaming(history: [], settings: defaultExecutionSettings(), listener: listener)
    return listener
}

private func streamCounting(_ connector: CountingScriptedChatConnector) -> RecordingListener {
    let listener = RecordingListener()
    connector.runCompletionStreaming(history: [], settings: defaultExecutionSettings(), listener: listener)
    return listener
}

// MARK: - Over-consumption: blocking repeats the last turn

@Suite("Scripted connectors repeat last turn once script is used up")
struct ScriptedOverconsumptionTests {

    @Test("scripted blocking repeats last turn")
    func blockingRepeatsLastTurn() {
        let connector = ScriptedChatConnector(
            makeInferenceResult(text: "first"),
            makeInferenceResult(text: "second")
        )
        #expect(connector.runCompletion(history: [], settings: defaultExecutionSettings()).text == "first")
        #expect(connector.runCompletion(history: [], settings: defaultExecutionSettings()).text == "second")
        #expect(connector.runCompletion(history: [], settings: defaultExecutionSettings()).text == "second")
        #expect(connector.callCount == 3)
    }

    @Test("scripted streaming repeats last turn")
    func streamingRepeatsLastTurn() {
        let connector = ScriptedChatConnector(
            makeInferenceResult(text: "first"),
            makeInferenceResult(text: "second")
        )
        #expect(stream(connector).chunks.first?.text == "first")
        #expect(stream(connector).chunks.first?.text == "second")
        #expect(stream(connector).chunks.first?.text == "second")
    }

    @Test("scripted blocking and streaming share script position")
    func sharedScriptPosition() {
        let connector = ScriptedChatConnector(
            makeInferenceResult(text: "first"),
            makeInferenceResult(text: "second")
        )
        #expect(connector.runCompletion(history: [], settings: defaultExecutionSettings()).text == "first")
        #expect(stream(connector).chunks.first?.text == "second")
    }

    @Test("counting blocking advances through the script")
    func countingBlockingAdvances() {
        let connector = CountingScriptedChatConnector(
            makeInferenceResult(text: "a"),
            makeInferenceResult(text: "b")
        )
        #expect(connector.runCompletion(history: [], settings: defaultExecutionSettings()).text == "a")
        #expect(connector.runCompletion(history: [], settings: defaultExecutionSettings()).text == "b")
        #expect(connector.runCompletion(history: [], settings: defaultExecutionSettings()).text == "b")
        #expect(connector.completionCallCount == 3)
        #expect(connector.streamingCallCount == 0)
    }

    @Test("counting streaming advances and counts separately from blocking")
    func countingStreamingAdvances() {
        let connector = CountingScriptedChatConnector(
            makeInferenceResult(text: "a"),
            makeInferenceResult(text: "b")
        )
        #expect(connector.runCompletion(history: [], settings: defaultExecutionSettings()).text == "a")
        #expect(streamCounting(connector).chunks.first?.text == "b")
        #expect(streamCounting(connector).chunks.first?.text == "b")
        #expect(connector.completionCallCount == 1)
        #expect(connector.streamingCallCount == 2)
    }
}

// MARK: - Empty script

@Suite("Scripted connectors with empty script")
struct ScriptedEmptyScriptTests {

    @Test("scripted blocking with empty script returns empty STOP result")
    func blockingEmptyReturnsStop() {
        let result = ScriptedChatConnector().runCompletion(history: [], settings: defaultExecutionSettings())
        #expect(result.text == "")
        #expect(result.finishReason == .stop)
        #expect(result.toolCalls.isEmpty)
    }

    @Test("scripted streaming with empty script emits only the final chunk")
    func streamingEmptyEmitsFinalOnly() {
        let listener = stream(ScriptedChatConnector())
        #expect(listener.chunks.count == 1)
        #expect(listener.chunks.first?.finishReason == .stop)
        #expect(listener.completeCount == 1)
        #expect(listener.errors.isEmpty)
    }

    @Test("counting blocking with empty script returns empty STOP result")
    func countingBlockingEmptyReturnsStop() {
        let result = CountingScriptedChatConnector().runCompletion(history: [], settings: defaultExecutionSettings())
        #expect(result.text == "")
        #expect(result.finishReason == .stop)
    }

    @Test("counting streaming with empty script emits only the final chunk")
    func countingStreamingEmptyEmitsFinalOnly() {
        let listener = streamCounting(CountingScriptedChatConnector())
        #expect(listener.chunks.count == 1)
        #expect(listener.chunks.first?.finishReason == .stop)
        #expect(listener.completeCount == 1)
    }
}

// MARK: - Tool-call argument escaping

@Suite("Scripted connectors escape tool-call arguments as JSON")
struct ScriptedEscapingTests {

    @Test("scripted streaming escapes quotes, backslashes and newlines")
    func scriptedEscaping() {
        let connector = ScriptedChatConnector(
            makeInferenceResult(
                text: "",
                finishReason: .toolCall,
                toolCalls: [ToolCall(id: "c1", name: "fn", arguments: ["q": "a\"b\\c\nd"])]
            )
        )
        let listener = stream(connector)
        let deltas = listener.chunks.compactMap { $0.toolCallChunk?.argumentsDelta }
        #expect(deltas == ["{\"q\":\"a\\\"b\\\\c\\nd\"}"])
        #expect(listener.chunks.last?.finishReason == .toolCall)
    }

    @Test("counting streaming escapes quotes, backslashes and newlines")
    func countingEscaping() {
        let connector = CountingScriptedChatConnector(
            makeInferenceResult(
                text: "",
                finishReason: .toolCall,
                toolCalls: [ToolCall(id: "c1", name: "fn", arguments: ["q": "a\"b\\c\nd"])]
            )
        )
        let listener = streamCounting(connector)
        let deltas = listener.chunks.compactMap { $0.toolCallChunk?.argumentsDelta }
        #expect(deltas == ["{\"q\":\"a\\\"b\\\\c\\nd\"}"])
    }
}

// MARK: - Finish reason and usage parity

@Suite("Scripted connectors forward finish reason and usage")
struct ScriptedForwardingTests {

    @Test("scripted streaming forwards text finish reason and usage")
    func scriptedForwarding() {
        let connector = ScriptedChatConnector(
            makeInferenceResult(
                text: "odd",
                finishReason: .other,
                usage: TokenUsage(promptTokens: 1, completionTokens: 2, totalTokens: 3)
            )
        )
        let listener = stream(connector)
        #expect(listener.chunks.last?.finishReason == .other)
        #expect(listener.completeCount == 1)
        #expect(listener.lastUsage?.promptTokens == 1)
        #expect(listener.lastUsage?.completionTokens == 2)
        #expect(listener.lastUsage?.totalTokens == 3)
    }

    @Test("counting streaming forwards text finish reason and usage")
    func countingForwarding() {
        let connector = CountingScriptedChatConnector(
            makeInferenceResult(
                text: "odd",
                finishReason: .other,
                usage: TokenUsage(promptTokens: 1, completionTokens: 2, totalTokens: 3)
            )
        )
        let listener = streamCounting(connector)
        #expect(listener.chunks.last?.finishReason == .other)
        #expect(listener.completeCount == 1)
        #expect(listener.lastUsage?.promptTokens == 1)
        #expect(listener.lastUsage?.completionTokens == 2)
        #expect(listener.lastUsage?.totalTokens == 3)
    }
}

// MARK: - Default runCompletion surfaces streaming errors

private final class FailingStreamingConnector: ChatCompletionConnector, @unchecked Sendable {
    func runCompletionStreaming(
        history: [ChatMessage],
        settings: ExecutionSettings,
        listener: any StreamingListener
    ) {
        listener.onChunk(chunk: StreamingChunk(text: "partial", index: 0, metadata: [:]))
        listener.onError(message: "boom")
    }

    func fetchModelId() -> String { "failing" }
    func fetchAttributes() -> [String: String] { [:] }
    func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "failing", attributes: [:]) }
    func cancel() {}
}

private final class OkStreamingConnector: ChatCompletionConnector, @unchecked Sendable {
    func runCompletionStreaming(
        history: [ChatMessage],
        settings: ExecutionSettings,
        listener: any StreamingListener
    ) {
        listener.onChunk(chunk: StreamingChunk(text: "hello", index: 0, metadata: [:]))
        listener.onChunk(chunk: StreamingChunk(text: "", index: 1, finishReason: .stop, metadata: [:]))
        listener.onComplete(usage: nil)
    }

    func fetchModelId() -> String { "ok" }
    func fetchAttributes() -> [String: String] { [:] }
    func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "ok", attributes: [:]) }
    func cancel() {}
}

@Suite("Default runCompletion surfaces streaming errors")
struct DefaultCompletionErrorTests {

    @Test("streaming error becomes OTHER result with error metadata")
    func streamingErrorSurfaced() {
        let result = FailingStreamingConnector().runCompletion(history: [], settings: defaultExecutionSettings())
        #expect(result.finishReason == .other)
        #expect(result.metadata["error"] == "boom")
    }

    @Test("no error leaves result unchanged")
    func noErrorUnchanged() {
        let result = OkStreamingConnector().runCompletion(history: [], settings: defaultExecutionSettings())
        #expect(result.text == "hello")
        #expect(result.finishReason == .stop)
        #expect(result.metadata["error"] == nil)
    }
}
