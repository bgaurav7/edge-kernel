import Foundation
import CortexKernelCore
import Testing
@testable import CortexKernel

private final class RecordingConnector: ChatCompletionConnector, @unchecked Sendable {
    let reply: String
    let replyModelId: String?
    let attributes: [String: String]
    nonisolated(unsafe) var calls: [[ChatMessage]] = []
    nonisolated(unsafe) var lastSettings: ExecutionSettings?

    init(reply: String = "pong", modelId: String? = nil, attributes: [String: String] = [:]) {
        self.reply = reply
        self.replyModelId = modelId
        self.attributes = attributes
    }

    func runCompletion(
        history: [ChatMessage],
        settings: ExecutionSettings
    ) -> InferenceResult {
        calls.append(history)
        lastSettings = settings
        return makeInferenceResult(text: reply)
    }

    func runCompletionStreaming(
        history: [ChatMessage],
        settings: ExecutionSettings,
        listener: StreamingListener
    ) {
        calls.append(history)
        lastSettings = settings
        listener.onChunk(chunk: StreamingChunk(text: reply, index: 0, metadata: [:]))
        listener.onComplete(usage: nil)
    }

    func fetchModelInfo() -> ModelInfo {
        ModelInfo(modelId: replyModelId ?? "stub", attributes: attributes)
    }

    func fetchModelId() -> String {
        replyModelId ?? "stub"
    }

    func fetchAttributes() -> [String: String] {
        attributes
    }

    func cancel() {}
}

@Suite("ChatCompletionAgent")
struct AgentTests {

    @Test("invoke inserts system instruction as first message")
    func systemInstructionFirst() throws {
        let connector = RecordingConnector()
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel, instructions: "You are a helpful assistant.")

        _ = try agent.invoke(userMessage: "Hello")

        let sent = connector.calls[0]
        #expect(sent[0].role == .system)
        #expect(sent[0].textContent == "You are a helpful assistant.")
    }

    @Test("invoke with empty instructions skips system message")
    func emptyInstructionsSkipsSystem() throws {
        let connector = RecordingConnector()
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel, instructions: "")

        _ = try agent.invoke(userMessage: "Hello")

        #expect(connector.calls[0][0].role == .user)
    }

    @Test("system instruction inserted only once across multiple turns")
    func systemInsertedOnce() throws {
        let connector = RecordingConnector()
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel, instructions: "Be concise.")

        _ = try agent.invoke(userMessage: "Turn 1")
        _ = try agent.invoke(userMessage: "Turn 2")

        let systemCount = connector.calls[1].filter { $0.role == .system }.count
        #expect(systemCount == 1)
    }

    @Test("invoke returns connector reply as response text")
    func responseText() throws {
        let kernel = try CortexKernel.builder().withChatCompletion(RecordingConnector(reply: "hello back")).build()
        let response = try ChatCompletionAgent(kernel: kernel).invoke(userMessage: "hi")
        #expect(response.text == "hello back")
    }

    @Test("invoke propagates modelId from fetchModelInfo")
    func modelIdPropagated() throws {
        let kernel = try CortexKernel.builder()
            .withChatCompletion(RecordingConnector(reply: "ok", modelId: "gemma-3n")).build()
        let response = try ChatCompletionAgent(kernel: kernel).invoke(userMessage: "hello")
        #expect(response.modelId == "gemma-3n")
    }

    @Test("invoke with default modelId returns 'stub'")
    func modelIdDefaultStub() throws {
        let kernel = try CortexKernel.builder().withChatCompletion(RecordingConnector()).build()
        let response = try ChatCompletionAgent(kernel: kernel).invoke(userMessage: "hello")
        #expect(response.modelId == "stub")
    }

    @Test("history grows correctly across turns")
    func historyGrowsAcrossTurns() throws {
        let connector = RecordingConnector(reply: "reply")
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel, instructions: "Be terse.")

        _ = try agent.invoke(userMessage: "First")
        _ = try agent.invoke(userMessage: "Second")

        let turn2 = connector.calls[1]
        #expect(turn2.count == 4)
        #expect(turn2[0].role == .system)
        #expect(turn2[1].role == .user)
        #expect(turn2[1].textContent == "First")
        #expect(turn2[2].role == .assistant)
        #expect(turn2[2].textContent == "reply")
        #expect(turn2[3].role == .user)
        #expect(turn2[3].textContent == "Second")
    }

    @Test("assistant reply is stored in history")
    func assistantReplyStored() throws {
        let connector = RecordingConnector(reply: "I am fine")
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel)

        _ = try agent.invoke(userMessage: "How are you?")
        _ = try agent.invoke(userMessage: "Next turn")

        let assistantMsg = connector.calls[1].first { $0.role == .assistant }
        #expect(assistantMsg?.textContent == "I am fine")
    }

    @Test("custom execution settings forwarded to connector")
    func customSettingsForwarded() throws {
        let connector = RecordingConnector()
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel)
        let settings = makeExecutionSettings(temperature: 0.5, maxTokens: 256)

        _ = try agent.invoke(userMessage: "hi", options: AgentInvokeOptions(executionSettings: settings))

        #expect(connector.lastSettings?.maxTokens == 256)
        #expect(connector.lastSettings?.temperature == Float(0.5))
    }

    @Test("kernel builder to agent response")
    func kernelBuilderToAgentResponse() throws {
        let connector = RecordingConnector(reply: "World")
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel, instructions: "You are a helpful assistant.")

        let response = try agent.invoke(userMessage: "Hello")

        #expect(response.text == "World")
    }

    // MARK: - Advanced Inference

    @Test("invokeJson sets JSON constraint")
    func invokeJson() throws {
        let connector = RecordingConnector()
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel)
        
        _ = try agent.invokeJson(userMessage: "Generate info")
        
        #expect(connector.lastSettings?.constrainedDecoding?.type == .jsonSchema)
        #expect(connector.lastSettings?.constrainedDecoding?.constraint == "{}")
    }

    @Test("invokeWithSchema sets schema constraint")
    func invokeWithSchema() throws {
        let connector = RecordingConnector()
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel)
        let schema = "{\"type\":\"object\"}"
        
        _ = try agent.invokeWithSchema(userMessage: "Generate info", jsonSchema: schema)
        
        #expect(connector.lastSettings?.constrainedDecoding?.type == .jsonSchema)
        #expect(connector.lastSettings?.constrainedDecoding?.constraint == schema)
    }

    // MARK: - Capabilities

    @Test("validateCapabilities throws when history has images but model lacks vision")
    func validateVisionFailure() throws {
        let connector = RecordingConnector(attributes: [:]) // supports_vision missing -> false
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel)
        
        agent.history.addUserImage(imageData: Data([0]), mimeType: "image/png")
        
        #expect(throws: Error.self) {
            try agent.validateCapabilities()
        }
    }

    @Test("validateCapabilities succeeds when history has images and model supports vision")
    func validateVisionSuccess() throws {
        let connector = RecordingConnector(attributes: [MetadataKeys.supportsVision: MetadataValues.valueTrue])
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel)
        
        agent.history.addUserImage(imageData: Data([0]), mimeType: "image/png")
        
        try agent.validateCapabilities() // should not throw
    }

    @Test("validateCapabilities throws when history has audio but model lacks audio")
    func validateAudioFailure() throws {
        let connector = RecordingConnector(attributes: [:])
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel)
        agent.history.addUserAudio(audioData: Data([1, 2, 3]))
        #expect(throws: Error.self) {
            try agent.validateCapabilities()
        }
    }

    @Test("validateCapabilities succeeds when history has audio and model supports audio")
    func validateAudioSuccess() throws {
        let connector = RecordingConnector(attributes: [MetadataKeys.supportsAudio: MetadataValues.valueTrue])
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel)
        agent.history.addUserAudio(audioData: Data([1, 2, 3]))
        try agent.validateCapabilities()
    }

    // MARK: - reset()

    @Test("reset clears conversation history")
    func resetClearsHistory() throws {
        let connector = RecordingConnector(reply: "reply")
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel, instructions: "Be terse.")

        _ = try agent.invoke(userMessage: "Turn 1")
        agent.reset()
        _ = try agent.invoke(userMessage: "After reset")

        let callAfterReset = connector.calls[1]
        #expect(callAfterReset.count == 2)
        #expect(callAfterReset[0].role == .system)
        #expect(callAfterReset[1].role == .user)
        #expect(callAfterReset[1].textContent == "After reset")
    }

    @Test("reset preserves instructions for next conversation")
    func resetPreservesInstructions() throws {
        let connector = RecordingConnector()
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel, instructions: "Be helpful.")

        _ = try agent.invoke(userMessage: "Hello")
        agent.reset()
        _ = try agent.invoke(userMessage: "Hi again")

        let afterReset = connector.calls[1]
        #expect(afterReset[0].role == .system)
        #expect(afterReset[0].textContent == "Be helpful.")
    }

    @Test("reset on empty history is safe")
    func resetOnEmptyHistoryIsSafe() throws {
        let kernel = try CortexKernel.builder().withChatCompletion(RecordingConnector()).build()
        let agent = ChatCompletionAgent(kernel: kernel)
        agent.reset()
        agent.reset()
    }

    @Test("reset clears lastToolCallLog")
    func resetClearsToolCallLog() throws {
        let connector = RecordingConnector()
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel)
        _ = try agent.invoke(userMessage: "hello")
        agent.reset()
        #expect(agent.lastToolCallLog.isEmpty)
    }
}
