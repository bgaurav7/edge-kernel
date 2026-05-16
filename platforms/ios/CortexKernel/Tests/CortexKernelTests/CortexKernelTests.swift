import Testing
@testable import CortexKernel

// MARK: - Fake connector

private final class FakeConnector: ChatCompletionConnector {
    func runCompletion(
        messages: [ChatMessage],
        settings: ExecutionSettings
    ) throws -> [ChatMessageContent] {
        [ChatMessageContent(content: "pong")]
    }
}

// MARK: - ServiceRegistry

@Suite("ServiceRegistry")
struct ServiceRegistryTests {

    @Test("register + getRequired returns same instance")
    func registerAndRetrieve() throws {
        let registry = ServiceRegistry()
        let connector = FakeConnector()
        registry.register((any ChatCompletionConnector).self, instance: connector)
        let retrieved = try registry.getRequired((any ChatCompletionConnector).self)
        #expect(retrieved === connector)
    }

    @Test("getOrNil returns nil for unregistered type")
    func getOrNilMissing() {
        let registry = ServiceRegistry()
        let result = registry.getOrNil((any ChatCompletionConnector).self)
        #expect(result == nil)
    }

    @Test("getRequired throws ServiceNotFoundError for missing type")
    func getRequiredThrows() {
        let registry = ServiceRegistry()
        #expect(throws: ServiceNotFoundError.self) {
            _ = try registry.getRequired((any ChatCompletionConnector).self)
        }
    }

    @Test("multiple services coexist by id")
    func multipleById() throws {
        let registry = ServiceRegistry()
        let primary = FakeConnector()
        let fallback = FakeConnector()
        registry.register((any ChatCompletionConnector).self, instance: primary, id: "primary")
        registry.register((any ChatCompletionConnector).self, instance: fallback, id: "fallback")
        let p = try registry.getRequired((any ChatCompletionConnector).self, id: "primary")
        let f = try registry.getRequired((any ChatCompletionConnector).self, id: "fallback")
        #expect(p === primary)
        #expect(f === fallback)
    }

    @Test("getAll returns every registered instance of a type")
    func getAllReturnsAll() {
        let registry = ServiceRegistry()
        registry.register((any ChatCompletionConnector).self, instance: FakeConnector(), id: "a")
        registry.register((any ChatCompletionConnector).self, instance: FakeConnector(), id: "b")
        let all = registry.getAll((any ChatCompletionConnector).self)
        #expect(all.count == 2)
    }
}

// MARK: - KernelBuilder / CortexKernel

@Suite("KernelBuilder + CortexKernel")
struct KernelBuilderTests {

    @Test("builder() static method works")
    func builderStatic() throws {
        let connector = FakeConnector()
        let kernel = CortexKernel.builder().addConnector(connector).build()
        let retrieved = try kernel.getRequiredService((any ChatCompletionConnector).self)
        #expect(retrieved === connector)
    }

    @Test("getService returns nil when no connector registered")
    func getServiceNil() {
        let kernel = CortexKernel.builder().build()
        let result = kernel.getService((any ChatCompletionConnector).self)
        #expect(result == nil)
    }

    @Test("KernelFactory createWithConnector produces usable kernel")
    func kernelFactory() throws {
        let connector = FakeConnector()
        let kernel = KernelFactory.createWithConnector(connector)
        let retrieved = try kernel.getRequiredService((any ChatCompletionConnector).self)
        #expect(retrieved === connector)
    }

    @Test("Kernel DSL shorthand wires connector")
    func kernelDSL() throws {
        let connector = FakeConnector()
        let kernel = Kernel { $0.addConnector(connector) }
        let retrieved = try kernel.getRequiredService((any ChatCompletionConnector).self)
        #expect(retrieved === connector)
    }
}

// MARK: - ChatHistory

@Suite("ChatHistory")
struct ChatHistoryTests {

    @Test("starts empty")
    func startsEmpty() {
        #expect(ChatHistory().messages.isEmpty)
    }

    @Test("appends messages in insertion order")
    func appendsInOrder() {
        let history = ChatHistory()
        history.addSystemMessage("sys")
        history.addUserMessage("hello")
        history.addAssistantMessage("hi")
        #expect(history.messages.count == 3)
        #expect(history.messages[0].role == .system)
        #expect(history.messages[1].role == .user)
        #expect(history.messages[2].role == .assistant)
    }

    @Test("message content is preserved")
    func contentPreserved() {
        let history = ChatHistory()
        history.addUserMessage("ping")
        #expect(history.messages[0].content == "ping")
    }
}

// MARK: - End-to-end

@Suite("Phase 1 end-to-end")
struct Phase1EndToEndTests {

    @Test("full Phase 1 flow returns response")
    func fullFlow() throws {
        let kernel = CortexKernel.builder().addConnector(FakeConnector()).build()
        let history = ChatHistory()
        history.addUserMessage("Hello")

        let chat = try kernel.getRequiredService((any ChatCompletionConnector).self)
        let result = try chat.runCompletion(messages: history.messages, settings: ExecutionSettings())

        #expect(result.count == 1)
        #expect(result[0].content == "pong")
    }
}

// MARK: - Phase 2 — ChatCompletionAgent

/// Records every connector call for assertion.
private final class RecordingConnector: ChatCompletionConnector {
    let reply: String
    let replyModelId: String?
    var calls: [[ChatMessage]] = []
    var lastSettings: ExecutionSettings?

    init(reply: String = "pong", modelId: String? = nil) {
        self.reply = reply
        self.replyModelId = modelId
    }

    func runCompletion(
        messages: [ChatMessage],
        settings: ExecutionSettings
    ) throws -> [ChatMessageContent] {
        calls.append(messages)
        lastSettings = settings
        return [ChatMessageContent(content: reply, modelId: replyModelId)]
    }
}

@Suite("Phase 2 — ChatCompletionAgent")
struct AgentPhase2Tests {

    // ── System instructions ────────────────────────────────────────────────

    @Test("invoke inserts system instruction as first message")
    func systemInstructionFirst() throws {
        let connector = RecordingConnector()
        let kernel = CortexKernel.builder().addConnector(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel, instructions: "You are a helpful assistant.")

        _ = try agent.invoke("Hello")

        let sent = connector.calls[0]
        #expect(sent[0].role == .system)
        #expect(sent[0].content == "You are a helpful assistant.")
    }

    @Test("invoke with empty instructions skips system message")
    func emptyInstructionsSkipsSystem() throws {
        let connector = RecordingConnector()
        let kernel = CortexKernel.builder().addConnector(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel, instructions: "")

        _ = try agent.invoke("Hello")

        #expect(connector.calls[0][0].role == .user)
    }

    @Test("system instruction inserted only once across multiple turns")
    func systemInsertedOnce() throws {
        let connector = RecordingConnector()
        let kernel = CortexKernel.builder().addConnector(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel, instructions: "Be concise.")

        _ = try agent.invoke("Turn 1")
        _ = try agent.invoke("Turn 2")

        let systemCount = connector.calls[1].filter { $0.role == .system }.count
        #expect(systemCount == 1)
    }

    // ── Response mapping ──────────────────────────────────────────────────

    @Test("invoke returns connector reply as response text")
    func responseText() throws {
        let kernel = CortexKernel.builder().addConnector(RecordingConnector(reply: "hello back")).build()
        let response = try ChatCompletionAgent(kernel: kernel).invoke("hi")
        #expect(response.text == "hello back")
    }

    @Test("invoke propagates modelId from connector")
    func modelIdPropagated() throws {
        let kernel = CortexKernel.builder()
            .addConnector(RecordingConnector(reply: "ok", modelId: "gemma-3n")).build()
        let response = try ChatCompletionAgent(kernel: kernel).invoke("hello")
        #expect(response.modelId == "gemma-3n")
    }

    @Test("invoke with no modelId returns nil")
    func modelIdNilWhenAbsent() throws {
        let kernel = CortexKernel.builder().addConnector(RecordingConnector()).build()
        let response = try ChatCompletionAgent(kernel: kernel).invoke("hello")
        #expect(response.modelId == nil)
    }

    // ── Multi-turn history ────────────────────────────────────────────────

    @Test("history grows correctly across turns")
    func historyGrowsAcrossTurns() throws {
        let connector = RecordingConnector(reply: "reply")
        let kernel = CortexKernel.builder().addConnector(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel, instructions: "Be terse.")

        _ = try agent.invoke("First")
        _ = try agent.invoke("Second")

        // turn 2 payload: [system, user1, assistant1, user2]
        let turn2 = connector.calls[1]
        #expect(turn2.count == 4)
        #expect(turn2[0].role == .system)
        #expect(turn2[1].role == .user)
        #expect(turn2[1].content == "First")
        #expect(turn2[2].role == .assistant)
        #expect(turn2[2].content == "reply")
        #expect(turn2[3].role == .user)
        #expect(turn2[3].content == "Second")
    }

    @Test("assistant reply is stored in history")
    func assistantReplyStored() throws {
        let connector = RecordingConnector(reply: "I am fine")
        let kernel = CortexKernel.builder().addConnector(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel)

        _ = try agent.invoke("How are you?")
        _ = try agent.invoke("Next turn")

        let assistantMsg = connector.calls[1].first { $0.role == .assistant }
        #expect(assistantMsg?.content == "I am fine")
    }

    // ── Invoke options ────────────────────────────────────────────────────

    @Test("custom execution settings forwarded to connector")
    func customSettingsForwarded() throws {
        let connector = RecordingConnector()
        let kernel = CortexKernel.builder().addConnector(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel)
        let settings = ExecutionSettings(maxTokens: 256, temperature: 0.5)

        _ = try agent.invoke("hi", options: AgentInvokeOptions(executionSettings: settings))

        #expect(connector.lastSettings?.maxTokens == 256)
        #expect(connector.lastSettings?.temperature == 0.5)
    }

    // ── Full Phase 2 flow ─────────────────────────────────────────────────

    @Test("full Phase 2 flow — kernel builder to agent response")
    func fullFlow() throws {
        let connector = RecordingConnector(reply: "World")
        let kernel = CortexKernel.builder().addConnector(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel, instructions: "You are a helpful assistant.")

        let response = try agent.invoke("Hello")

        #expect(response.text == "World")
    }
}
