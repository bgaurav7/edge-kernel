import Testing
@testable import CortexKernel

// MARK: - Fake connector

private final class FakeConnector: ChatCompletionConnector {
    func runCompletion(
        messages: [ChatMessage],
        settings: ExecutionSettings
    ) throws -> InferenceResult {
        InferenceResult(text: "pong")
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

        #expect(result.text == "pong")
    }
}

// MARK: - Phase 2 — ChatCompletionAgent

/// Records every connector call for assertion.
private final class RecordingConnector: ChatCompletionConnector, @unchecked Sendable {
    let reply: String
    let replyModelId: String?
    nonisolated(unsafe) var calls: [[ChatMessage]] = []
    nonisolated(unsafe) var lastSettings: ExecutionSettings?

    init(reply: String = "pong", modelId: String? = nil) {
        self.reply = reply
        self.replyModelId = modelId
    }

    func runCompletion(
        messages: [ChatMessage],
        settings: ExecutionSettings
    ) throws -> InferenceResult {
        calls.append(messages)
        lastSettings = settings
        return InferenceResult(text: reply, modelId: replyModelId)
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

// MARK: - Phase 3 — KernelPromptTemplate

@Suite("Phase 3 — KernelPromptTemplate")
struct TemplatePhase3Tests {

    // ── Construction ──────────────────────────────────────────────────────

    @Test("template stores name and template string")
    func storesNameAndTemplate() {
        let t = KernelPromptTemplate(name: "My Template", template: "Hello {{name}}")
        #expect(t.name == "My Template")
        #expect(t.template == "Hello {{name}}")
    }

    @Test("default name is Template")
    func defaultName() {
        let t = KernelPromptTemplate(template: "Hello")
        #expect(t.name == "Template")
    }

    // ── variables ─────────────────────────────────────────────────────────

    @Test("variables extracts single placeholder")
    func singleVariable() {
        let t = KernelPromptTemplate(template: "Summarize: {{text}}")
        #expect(t.variables == ["text"])
    }

    @Test("variables extracts multiple distinct placeholders in order")
    func multipleVariables() {
        let t = KernelPromptTemplate(template: "Translate {{text}} to {{language}}")
        #expect(t.variables == ["text", "language"])
    }

    @Test("variables deduplicates repeated placeholder")
    func deduplicates() {
        let t = KernelPromptTemplate(template: "{{x}} and {{x}} again")
        #expect(t.variables == ["x"])
    }

    @Test("variables returns empty array when no placeholders")
    func noVariables() {
        let t = KernelPromptTemplate(template: "No variables here.")
        #expect(t.variables.isEmpty)
    }

    // ── render ────────────────────────────────────────────────────────────

    @Test("render substitutes single variable")
    func renderSingle() {
        let t = KernelPromptTemplate(template: "Hello, {{name}}!")
        #expect(t.render(["name": "Alice"]) == "Hello, Alice!")
    }

    @Test("render substitutes multiple variables")
    func renderMultiple() {
        let t = KernelPromptTemplate(template: "{{greeting}}, {{name}}!")
        #expect(t.render(["greeting": "Hi", "name": "Bob"]) == "Hi, Bob!")
    }

    @Test("render leaves missing keys as-is")
    func renderMissingKeys() {
        let t = KernelPromptTemplate(template: "Hello, {{name}}! You are {{age}} years old.")
        let result = t.render(["name": "Alice"])
        #expect(result == "Hello, Alice! You are {{age}} years old.")
    }

    @Test("render with empty variables returns template unchanged")
    func renderEmpty() {
        let t = KernelPromptTemplate(template: "Value: {{x}}")
        #expect(t.render() == "Value: {{x}}")
    }

    @Test("render with no placeholders returns template unchanged")
    func renderNoPlaceholders() {
        let t = KernelPromptTemplate(template: "Static prompt.")
        #expect(t.render(["unused": "value"]) == "Static prompt.")
    }

    @Test("render converts non-string values to string")
    func renderIntValue() {
        let t = KernelPromptTemplate(template: "Count: {{n}}")
        #expect(t.render(["n": 42]) == "Count: 42")
    }

    // ── ChatCompletionAgent.invoke(template:variables:) ───────────────────

    private final class EchoConnector: ChatCompletionConnector, @unchecked Sendable {
        nonisolated(unsafe) var lastMessage = ""
        func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
            lastMessage = messages.last?.content ?? ""
            return InferenceResult(text: "echo: \(lastMessage)")
        }
    }

    @Test("agent invoke with template sends rendered prompt")
    func agentInvokeRendered() throws {
        let connector = EchoConnector()
        let kernel = CortexKernel.builder().addConnector(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel)
        let template = KernelPromptTemplate(name: "Summarize", template: "Summarize: {{text}}")
        _ = try agent.invoke(template: template, variables: ["text": "hello world"])
        #expect(connector.lastMessage == "Summarize: hello world")
    }

    @Test("agent invoke with template returns response from connector")
    func agentInvokeResponse() throws {
        let connector = EchoConnector()
        let kernel = CortexKernel.builder().addConnector(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel)
        let template = KernelPromptTemplate(template: "Ping {{x}}")
        let response = try agent.invoke(template: template, variables: ["x": "!"])
        #expect(response.text == "echo: Ping !")
    }

    @Test("agent invoke with template uses default empty variables")
    func agentInvokeDefaultVars() throws {
        let connector = EchoConnector()
        let kernel = CortexKernel.builder().addConnector(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel)
        let template = KernelPromptTemplate(template: "Hello {{name}}")
        _ = try agent.invoke(template: template)
        #expect(connector.lastMessage == "Hello {{name}}")
    }

    // ── Full Phase 3 flow ─────────────────────────────────────────────────

    @Test("full Phase 3 flow — template to agent response")
    func fullFlow() throws {
        let connector = EchoConnector()
        let kernel = CortexKernel.builder().addConnector(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel, instructions: "You are a helpful assistant.")
        let template = KernelPromptTemplate(
            name: "Summarize",
            template: "Summarize the following text:\n\n{{text}}"
        )
        let response = try agent.invoke(
            template: template,
            variables: ["text": "CortexKernel is an on-device AI SDK."]
        )
        #expect(response.text.contains("CortexKernel"))
    }
}

// MARK: - Phase 4 — Plugin System

@Suite("Phase 4 — Plugin System")
struct PluginPhase4Tests {

    // ── Helpers ───────────────────────────────────────────────────────────

    private func echoPlugin(name: String = "Echo") -> Plugin {
        Plugin(name: name, description: "Test plugin")
            .addFunction(KernelFunctionDefinition(
                metadata: KernelFunctionMetadata(
                    pluginName: name, name: "echo",
                    description: "Echoes input",
                    parameters: [KernelParameterMetadata(name: "text", description: "Input")]
                ),
                handler: { args in .success(args["text"] ?? "") }
            ))
            .addFunction(KernelFunctionDefinition(
                metadata: KernelFunctionMetadata(pluginName: name, name: "reverse"),
                handler: { args in .success(String((args["text"] ?? "").reversed())) }
            ))
    }

    // ── KernelParameterMetadata ───────────────────────────────────────────

    @Test("KernelParameterMetadata stores fields")
    func paramMetadataFields() {
        let p = KernelParameterMetadata(name: "text", description: "Some text", isRequired: false)
        #expect(p.name == "text")
        #expect(p.description == "Some text")
        #expect(p.isRequired == false)
    }

    @Test("KernelParameterMetadata defaults isRequired to true")
    func paramMetadataDefaultRequired() {
        #expect(KernelParameterMetadata(name: "x").isRequired == true)
    }

    // ── KernelFunctionMetadata ────────────────────────────────────────────

    @Test("KernelFunctionMetadata builds fullyQualifiedName")
    func fullyQualifiedName() {
        let meta = KernelFunctionMetadata(pluginName: "Weather", name: "getForecast")
        #expect(meta.fullyQualifiedName == "Weather.getForecast")
    }

    // ── Plugin ────────────────────────────────────────────────────────────

    @Test("Plugin stores name and description")
    func pluginFields() {
        let p = Plugin(name: "Weather", description: "Provides weather")
        #expect(p.name == "Weather")
        #expect(p.description == "Provides weather")
    }

    @Test("Plugin registers functions by name")
    func pluginFunctions() {
        let plugin = echoPlugin()
        #expect(plugin.functions["echo"] != nil)
        #expect(plugin.functions["reverse"] != nil)
    }

    @Test("addFunction stamps pluginName onto metadata")
    func addFunctionStampsPluginName() {
        let plugin = echoPlugin(name: "MyPlugin")
        #expect(plugin.functions["echo"]?.metadata.pluginName == "MyPlugin")
    }

    // ── KernelFunctionDefinition invocation ───────────────────────────────

    @Test("KernelFunctionDefinition invoke returns result")
    func fnInvoke() throws {
        let fn = KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(pluginName: "T", name: "greet"),
            handler: { args in .success("Hello, \(args["name"] ?? "World")!") }
        )
        let result = try fn.invoke(arguments: ["name": "Alice"])
        #expect(result.value == "Hello, Alice!")
    }

    // ── FunctionResult ────────────────────────────────────────────────────

    @Test("FunctionResult success isSuccess and value")
    func resultSuccess() {
        let r = FunctionResult.success("ok")
        #expect(r.isSuccess == true)
        #expect(r.value == "ok")
    }

    @Test("FunctionResult failure isSuccess false and value nil")
    func resultFailure() {
        let r = FunctionResult.failure("oops")
        #expect(r.isSuccess == false)
        #expect(r.value == nil)
    }

    @Test("FunctionResult success getOrThrow returns value")
    func getOrThrowSuccess() throws {
        #expect(try FunctionResult.success("hi").getOrThrow() == "hi")
    }

    @Test("FunctionResult failure getOrThrow throws")
    func getOrThrowFailure() {
        #expect(throws: FunctionInvocationError.self) {
            _ = try FunctionResult.failure("bad").getOrThrow()
        }
    }

    // ── PluginRegistry ────────────────────────────────────────────────────

    @Test("PluginRegistry starts empty")
    func registryStartsEmpty() {
        #expect(PluginRegistry().isEmpty == true)
    }

    @Test("PluginRegistry add and getPlugin")
    func registryAddAndGet() {
        let registry = PluginRegistry()
        let plugin = echoPlugin()
        registry.add(plugin)
        #expect(registry.getPlugin(named: "Echo") === plugin)
    }

    @Test("PluginRegistry getPlugin returns nil for unknown name")
    func registryGetUnknown() {
        #expect(PluginRegistry().getPlugin(named: "Unknown") == nil)
    }

    @Test("PluginRegistry getFunction returns function")
    func registryGetFunction() {
        let registry = PluginRegistry()
        registry.add(echoPlugin())
        #expect(registry.getFunction(pluginName: "Echo", functionName: "echo") != nil)
    }

    @Test("PluginRegistry getFunction returns nil for unknown function")
    func registryGetUnknownFunction() {
        let registry = PluginRegistry()
        registry.add(echoPlugin())
        #expect(registry.getFunction(pluginName: "Echo", functionName: "nonexistent") == nil)
    }

    @Test("PluginRegistry allFunctions returns flat list")
    func registryAllFunctions() {
        let registry = PluginRegistry()
        registry.add(echoPlugin())
        #expect(registry.allFunctions.count == 2)
        #expect(registry.allFunctions.contains { $0.name == "echo" })
    }

    @Test("PluginRegistry allPlugins returns all added")
    func registryAllPlugins() {
        let registry = PluginRegistry()
        registry.add(echoPlugin(name: "A"))
        registry.add(echoPlugin(name: "B"))
        #expect(registry.allPlugins.count == 2)
    }

    // ── KernelBuilder.addPlugin ───────────────────────────────────────────

    @Test("KernelBuilder addPlugin makes plugin available on kernel")
    func builderAddPlugin() {
        let kernel = CortexKernel.builder().addPlugin(echoPlugin()).build()
        #expect(kernel.plugins.getPlugin(named: "Echo") != nil)
    }

    // ── CortexKernel.invokeFunction ───────────────────────────────────────

    @Test("invokeFunction returns success for valid call")
    func kernelInvokeSuccess() throws {
        let kernel = CortexKernel.builder().addPlugin(echoPlugin()).build()
        let result = try kernel.invokeFunction("Echo", "echo", arguments: ["text": "hello"])
        #expect(result.value == "hello")
    }

    @Test("invokeFunction throws PluginNotFoundError for unknown plugin")
    func kernelInvokeUnknownPlugin() {
        let kernel = CortexKernel.builder().build()
        #expect(throws: PluginNotFoundError.self) {
            _ = try kernel.invokeFunction("Ghost", "fn")
        }
    }

    @Test("invokeFunction throws FunctionNotFoundError for unknown function")
    func kernelInvokeUnknownFunction() {
        let kernel = CortexKernel.builder().addPlugin(echoPlugin()).build()
        #expect(throws: FunctionNotFoundError.self) {
            _ = try kernel.invokeFunction("Echo", "nonexistent")
        }
    }

    @Test("invokeFunction handler can return failure result")
    func kernelInvokeFailureResult() throws {
        let plugin = Plugin(name: "Test")
            .addFunction(KernelFunctionDefinition(
                metadata: KernelFunctionMetadata(pluginName: "Test", name: "fail"),
                handler: { _ in .failure("deliberate") }
            ))
        let kernel = CortexKernel.builder().addPlugin(plugin).build()
        let result = try kernel.invokeFunction("Test", "fail")
        #expect(result.isSuccess == false)
    }

    @Test("invokeFunction wraps handler throw in FunctionInvocationError")
    func kernelInvokeHandlerThrows() {
        let plugin = Plugin(name: "Test")
            .addFunction(KernelFunctionDefinition(
                metadata: KernelFunctionMetadata(pluginName: "Test", name: "boom"),
                handler: { _ in throw FunctionInvocationError(message: "BOOM") }
            ))
        let kernel = CortexKernel.builder().addPlugin(plugin).build()
        #expect(throws: FunctionInvocationError.self) {
            _ = try kernel.invokeFunction("Test", "boom")
        }
    }

    // ── Full Phase 4 flow ─────────────────────────────────────────────────

    @Test("full Phase 4 flow — register plugin and invoke function")
    func fullFlow() throws {
        let plugin = Plugin(name: "Calc", description: "Simple arithmetic")
            .addFunction(KernelFunctionDefinition(
                metadata: KernelFunctionMetadata(
                    pluginName: "Calc", name: "add",
                    description: "Adds two numbers",
                    parameters: [
                        KernelParameterMetadata(name: "a", description: "First number"),
                        KernelParameterMetadata(name: "b", description: "Second number"),
                    ]
                ),
                handler: { args in
                    let a = Double(args["a"] ?? "0") ?? 0
                    let b = Double(args["b"] ?? "0") ?? 0
                    return .success("\(a + b)")
                }
            ))

        let kernel = CortexKernel.builder().addPlugin(plugin).build()
        let result = try kernel.invokeFunction("Calc", "add", arguments: ["a": "3", "b": "4"])
        #expect(result.value == "7.0")
    }
}
