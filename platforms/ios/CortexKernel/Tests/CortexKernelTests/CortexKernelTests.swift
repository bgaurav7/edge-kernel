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
