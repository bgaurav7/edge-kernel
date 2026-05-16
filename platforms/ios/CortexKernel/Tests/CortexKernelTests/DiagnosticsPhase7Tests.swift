import Testing
@testable import CortexKernel

// MARK: - Test doubles

private final class FixedConnector: ChatCompletionConnector {
    let text: String
    let modelId: String?
    let usage: TokenUsage?
    let thinking: String?

    init(
        text: String = "done",
        modelId: String? = "test-model",
        usage: TokenUsage? = nil,
        thinking: String? = nil
    ) {
        self.text = text
        self.modelId = modelId
        self.usage = usage
        self.thinking = thinking
    }

    func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
        InferenceResult(text: text, modelId: modelId, usage: usage, thinkingContent: thinking)
    }
}

/// First call returns a tool call; second returns text.
private final class ToolThenTextConnector: ChatCompletionConnector, @unchecked Sendable {
    let toolText: String
    let perTurnUsage: TokenUsage
    nonisolated(unsafe) private var callCount = 0

    init(toolText: String = "done after tool", perTurnUsage: TokenUsage = TokenUsage(promptTokens: 10, completionTokens: 5)) {
        self.toolText = toolText
        self.perTurnUsage = perTurnUsage
    }

    func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
        callCount += 1
        if callCount == 1 {
            return InferenceResult(
                toolCalls: [ToolCall(id: "c1", name: "echo.echo", arguments: ["text": "hello"])],
                modelId: "tool-model",
                usage: perTurnUsage
            )
        }
        return InferenceResult(text: toolText, modelId: "tool-model", usage: perTurnUsage)
    }
}

private func makeEchoPlugin() -> Plugin {
    Plugin(name: "echo", description: "Echoes input")
        .addFunction(KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(
                pluginName: "echo",
                name: "echo",
                description: "Echoes text",
                parameters: [KernelParameterMetadata(name: "text", description: "text to echo")]
            ),
            handler: { args in .success(args["text"] ?? "") }
        ))
}

private func buildKernel(_ connector: any ChatCompletionConnector, plugin: Plugin? = nil) -> CortexKernel {
    let builder = CortexKernel.builder().addConnector(connector)
    if let plugin { builder.addPlugin(plugin) }
    return builder.build()
}

// MARK: - TokenUsage

@Suite("Phase 7 — TokenUsage")
struct TokenUsageTests {

    @Test("addition accumulates prompt and completion tokens")
    func addition() {
        let a = TokenUsage(promptTokens: 10, completionTokens: 5)
        let b = TokenUsage(promptTokens: 20, completionTokens: 15)
        let sum = a + b
        #expect(sum.promptTokens == 30)
        #expect(sum.completionTokens == 20)
        #expect(sum.totalTokens == 50)
    }

    @Test("totalTokens is sum of prompt and completion")
    func totalTokens() {
        let u = TokenUsage(promptTokens: 100, completionTokens: 50)
        #expect(u.totalTokens == 150)
    }

    @Test("default values are zero")
    func defaults() {
        let u = TokenUsage()
        #expect(u.promptTokens == 0)
        #expect(u.completionTokens == 0)
        #expect(u.totalTokens == 0)
    }
}

// MARK: - AgentDiagnostics present on every invoke

@Suite("Phase 7 — AgentDiagnostics on invoke")
struct AgentDiagnosticsInvokeTests {

    @Test("invoke returns diagnostics")
    func diagnosticsPresent() throws {
        let agent = ChatCompletionAgent(kernel: buildKernel(FixedConnector()))
        let response = try agent.invoke("hello")
        #expect(response.diagnostics != nil)
    }

    @Test("diagnostics usage reflects connector report")
    func usageFromConnector() throws {
        let usage = TokenUsage(promptTokens: 12, completionTokens: 6)
        let agent = ChatCompletionAgent(kernel: buildKernel(FixedConnector(usage: usage)))
        let diag = try agent.invoke("hello").diagnostics!
        #expect(diag.usage?.promptTokens == 12)
        #expect(diag.usage?.completionTokens == 6)
        #expect(diag.usage?.totalTokens == 18)
    }

    @Test("diagnostics usage is nil when connector omits it")
    func usageNilWhenAbsent() throws {
        let agent = ChatCompletionAgent(kernel: buildKernel(FixedConnector(usage: nil)))
        #expect(try agent.invoke("hi").diagnostics!.usage == nil)
    }

    @Test("diagnostics thinking propagated from connector")
    func thinkingPropagated() throws {
        let connector = FixedConnector(thinking: "Let me reason...")
        let agent = ChatCompletionAgent(kernel: buildKernel(connector))
        #expect(try agent.invoke("think").diagnostics!.thinking == "Let me reason...")
    }

    @Test("diagnostics thinking is nil when connector omits it")
    func thinkingNilWhenAbsent() throws {
        let agent = ChatCompletionAgent(kernel: buildKernel(FixedConnector()))
        #expect(try agent.invoke("hi").diagnostics!.thinking == nil)
    }
}

// MARK: - Timings

@Suite("Phase 7 — ExecutionTimings")
struct ExecutionTimingsTests {

    @Test("timings totalMs is non-negative")
    func totalMsNonNegative() throws {
        let agent = ChatCompletionAgent(kernel: buildKernel(FixedConnector()))
        let timings = try agent.invoke("hi").diagnostics!.timings!
        #expect(timings.totalMs >= 0)
    }

    @Test("plain invoke has iterationCount of 1")
    func plainIterationCount() throws {
        let agent = ChatCompletionAgent(kernel: buildKernel(FixedConnector()))
        #expect(try agent.invoke("hi").diagnostics!.timings!.iterationCount == 1)
    }
}

// MARK: - Tool-call loop diagnostics

@Suite("Phase 7 — Tool-call loop diagnostics")
struct ToolLoopDiagnosticsTests {

    @Test("tool calls populated after loop")
    func toolCallsPopulated() throws {
        let connector = ToolThenTextConnector()
        let agent = ChatCompletionAgent(kernel: buildKernel(connector, plugin: makeEchoPlugin()))
        let diag = try agent.invoke("trigger").diagnostics!
        #expect(diag.toolCalls.count == 1)
        #expect(diag.toolCalls[0].call.name == "echo.echo")
        #expect(diag.toolCalls[0].result == "hello")
    }

    @Test("usage accumulates across tool iterations")
    func usageAccumulates() throws {
        let perTurn = TokenUsage(promptTokens: 10, completionTokens: 5)
        let connector = ToolThenTextConnector(perTurnUsage: perTurn)
        let agent = ChatCompletionAgent(kernel: buildKernel(connector, plugin: makeEchoPlugin()))
        let diag = try agent.invoke("trigger").diagnostics!
        // 2 turns × (10 prompt + 5 completion)
        #expect(diag.usage?.promptTokens == 20)
        #expect(diag.usage?.completionTokens == 10)
    }

    @Test("iteration count equals tool turns plus final answer turn")
    func iterationCount() throws {
        let connector = ToolThenTextConnector()
        let agent = ChatCompletionAgent(kernel: buildKernel(connector, plugin: makeEchoPlugin()))
        let diag = try agent.invoke("trigger").diagnostics!
        #expect(diag.timings?.iterationCount == 2)
    }
}

// MARK: - ModelMetadata

@Suite("Phase 7 — ModelMetadata")
struct ModelMetadataTests {

    @Test("defaults produce unknown strings and nil contextWindow")
    func defaults() {
        let meta = ModelMetadata()
        #expect(meta.connectorId == "unknown")
        #expect(meta.modelId == "unknown")
        #expect(meta.contextWindow == nil)
        #expect(meta.modalities == ["text"])
    }

    @Test("custom values stored correctly")
    func customValues() {
        let meta = ModelMetadata(
            connectorId: "litert",
            modelId: "gemma-3-2b",
            backend: "on-device",
            contextWindow: 8192
        )
        #expect(meta.connectorId == "litert")
        #expect(meta.modelId == "gemma-3-2b")
        #expect(meta.backend == "on-device")
        #expect(meta.contextWindow == 8192)
    }

    @Test("AgentDiagnostics modelInfo is nil by default")
    func modelInfoNilByDefault() {
        #expect(AgentDiagnostics().modelInfo == nil)
    }

    @Test("AgentDiagnostics modelInfo can be set")
    func modelInfoSet() {
        let meta = ModelMetadata(connectorId: "litert", modelId: "gemma-3-2b")
        let diag = AgentDiagnostics(modelInfo: meta)
        #expect(diag.modelInfo?.connectorId == "litert")
    }
}
