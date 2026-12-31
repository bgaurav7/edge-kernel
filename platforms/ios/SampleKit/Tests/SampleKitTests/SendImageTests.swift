import EdgeKernel
import Foundation
import Testing

/// Mirrors the Android sample's SendImageTest: one prompt, one image, one model call.
///
/// EdgeKernelSample has no unit-test target, so this lives in SampleKit and guards the SDK
/// path its `sendImage` relies on: `ChatHistory.addUserImage` plus a single
/// `ChatCompletionAgent.invoke` carrying the prompt exactly once.
private final class ImageStubConnector: ChatCompletionConnector, @unchecked Sendable {
    var seenHistories: [[ChatMessage]] = []
    var callCount = 0

    func runCompletion(history: [ChatMessage], settings: ExecutionSettings) -> InferenceResult {
        seenHistories.append(history)
        callCount += 1
        return InferenceResult(text: "described", finishReason: .stop, toolCalls: [], metadata: [:])
    }

    func runCompletionStreaming(
        history: [ChatMessage],
        settings: ExecutionSettings,
        listener: any StreamingListener
    ) {
        seenHistories.append(history)
        callCount += 1
        listener.onChunk(chunk: StreamingChunk(text: "described", index: 0, metadata: [:]))
        listener.onChunk(chunk: StreamingChunk(text: "", index: 1, finishReason: .stop, metadata: [:]))
        listener.onComplete(usage: nil)
    }

    func fetchModelId() -> String { "fake-vision" }
    func fetchAttributes() -> [String: String] { [:] }
    func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "fake-vision", attributes: [:]) }
    func cancel() {}
}

private func promptCount(_ history: [ChatMessage], _ prompt: String) -> Int {
    history.flatMap(\.parts).filter { $0.text == prompt }.count
}

private func imageCount(_ history: [ChatMessage]) -> Int {
    history.flatMap(\.parts).filter { $0.type == .image }.count
}

@Suite("Send image")
struct SendImageTests {
    private func agent(_ connector: ImageStubConnector) throws -> ChatCompletionAgent {
        let kernel = try Kernel.builder().withChatCompletion(connector).build()
        return ChatCompletionAgent(kernel: kernel)
    }

    @Test func blockingSendAddsPromptOnceAndImageOnce() throws {
        let connector = ImageStubConnector()
        let agent = try agent(connector)
        agent.history.addUserImage(imageData: Data([1, 2, 3]), mimeType: "image/png")

        _ = try agent.invoke(userMessage: "Describe this")

        let history = agent.history.messages
        #expect(promptCount(history, "Describe this") == 1)
        #expect(imageCount(history) == 1)
        // The image reached the model in the same request as the prompt.
        #expect(connector.seenHistories.count == 1)
        #expect(connector.seenHistories[0].contains { $0.parts.contains { $0.type == .image } })
        #expect(promptCount(connector.seenHistories[0], "Describe this") == 1)
    }

    @Test func streamingSendAddsPromptOnceAndImageOnce() async throws {
        let connector = ImageStubConnector()
        let agent = try agent(connector)
        agent.history.addUserImage(imageData: Data([4, 5, 6]), mimeType: "image/png")

        for try await _ in try agent.invokeStreaming(userMessage: "Describe this") {}

        let history = agent.history.messages
        #expect(promptCount(history, "Describe this") == 1)
        #expect(imageCount(history) == 1)
        #expect(connector.seenHistories.count == 1)
        #expect(connector.seenHistories[0].contains { $0.parts.contains { $0.type == .image } })
        #expect(promptCount(connector.seenHistories[0], "Describe this") == 1)
    }
}
