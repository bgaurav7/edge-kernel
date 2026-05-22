import CortexKernelCore

import Testing
@testable import CortexKernel

private final class FakeConnector: ChatCompletionConnector {
    func runCompletion(
        history: [ChatMessage],
        settings: ExecutionSettings
    ) -> InferenceResult {
        makeInferenceResult(text: "pong")
    }

    func runCompletionStreaming(
        history: [ChatMessage],
        settings: ExecutionSettings,
        listener: any StreamingListener
    ) {
        listener.onChunk(chunk: StreamingChunk(text: "pong", index: 0, metadata: [:]))
        listener.onComplete(usage: nil)
    }

    func fetchModelId() -> String { "fake" }
    func fetchAttributes() -> [String: String] { [:] }
    func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "fake", attributes: [:]) }
    func cancel() {}
}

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

@Suite("KernelBuilder + CortexKernel")
struct KernelBuilderTests {

    @Test("builder() static method works")
    func builderStatic() throws {
        let connector = FakeConnector()
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let retrieved = try kernel.getRequiredService((any ChatCompletionConnector).self)
        #expect(retrieved === connector)
    }

    @Test("getService returns nil when no connector registered")
    func getServiceNil() throws {
        let kernel = try CortexKernel.builder().build(allowMissingChatCompletion: true)
        let result = kernel.getService((any ChatCompletionConnector).self)
        #expect(result == nil)
    }

    @Test("build fails without ChatCompletionConnector")
    func buildRequiresChatConnector() {
        #expect(throws: KernelConfigurationError.self) {
            _ = try CortexKernel.builder().build()
        }
    }

    @Test("duplicate plugin name fails at build")
    func duplicatePluginFails() {
        let plugin = Plugin(name: "Echo", description: "echo")
            .addFunction(KernelFunctionDefinition(
                metadata: KernelFunctionMetadata(pluginName: "Echo", name: "echo", description: "echo"),
                handler: { _ in .success("ok") }
            ))
        #expect(throws: KernelConfigurationError.self) {
            _ = try CortexKernel.builder()
                .withChatCompletion(FakeConnector())
                .withPlugin(plugin)
                .withPlugin(plugin)
                .build()
        }
    }

    @Test("KernelFactory createWithConnector produces usable kernel")
    func kernelFactory() throws {
        let connector = FakeConnector()
        let kernel = try KernelFactory.createWithConnector(connector)
        let retrieved = try kernel.getRequiredService((any ChatCompletionConnector).self)
        #expect(retrieved === connector)
    }

    @Test("builder wires connector")
    func builderWiresConnector() throws {
        let connector = FakeConnector()
        let kernel = try KernelBuilder()
            .withChatCompletion(connector).build()
        let retrieved = try kernel.getRequiredService((any ChatCompletionConnector).self)
        #expect(retrieved === connector)
    }

    @Test("connector completion flow returns response with Core InferenceResult")
    func connectorCompletionFlow() throws {
        let kernel = try CortexKernel.builder().withChatCompletion(FakeConnector()).build()
        let history = ChatHistory()
        history.addUserMessage("Hello")

        let chat = try kernel.getRequiredService((any ChatCompletionConnector).self)
        let result = try chat.runCompletion(history: history.messages, settings: defaultExecutionSettings())

        #expect(result.text == "pong")
        #expect(result.finishReason == .stop)
    }
}
