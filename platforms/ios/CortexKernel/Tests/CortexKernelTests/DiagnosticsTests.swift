import CortexKernelCore

import Testing
@testable import CortexKernel

// MARK: - Test doubles

private final class FixedConnector: ChatCompletionConnector {
    let text: String
    let usage: TokenUsage?
    let thinking: String?
    let modelIdStr: String

    init(
        text: String = "done",
        modelId: String = "test-model",
        usage: TokenUsage? = nil,
        thinking: String? = nil
    ) {
        self.text = text
        self.modelIdStr = modelId
        self.usage = usage
        self.thinking = thinking
    }

    func runCompletionStreaming(
        history: [ChatMessage],
        settings: ExecutionSettings,
        listener: any StreamingListener
    ) {
        var metadata: [String: String] = [:]
        if let thinking = thinking {
            metadata[MetadataKeys.thinking] = thinking
        }
        listener.onChunk(chunk: StreamingChunk(text: text, index: 0, metadata: metadata))
        listener.onComplete(usage: usage)
    }

    func fetchModelId() -> String { modelIdStr }
    func fetchAttributes() -> [String: String] { [:] }
    func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: modelIdStr, attributes: [:]) }
    func cancel() {}
}

/// First call returns a tool call; second returns text.
private final class ToolThenTextConnector: ChatCompletionConnector, @unchecked Sendable {
    let toolText: String
    let perTurnUsage: TokenUsage
    nonisolated(unsafe) private var callCount = 0

    init(
        toolText: String = "done after tool",
        perTurnUsage: TokenUsage = TokenUsage(promptTokens: 10, completionTokens: 5, totalTokens: 15)
    ) {
        self.toolText = toolText
        self.perTurnUsage = perTurnUsage
    }

    func runCompletionStreaming(
        history: [ChatMessage],
        settings: ExecutionSettings,
        listener: any StreamingListener
    ) {
        callCount += 1
        if callCount == 1 {
            let call = ToolCall(id: "c1", name: "echo.echo", arguments: ["text": "hello"])
            var chunk = StreamingChunk(text: "", index: 0, metadata: [:])
            chunk.toolCallChunk = ToolCallChunk(
                index: 0,
                id: call.id,
                name: call.name,
                argumentsDelta: "{\"text\":\"hello\"}"
            )
            listener.onChunk(chunk: chunk)
            listener.onChunk(chunk: StreamingChunk(text: "", index: 1, finishReason: .toolCall, metadata: [:]))
            listener.onComplete(usage: perTurnUsage)
        } else {
            listener.onChunk(chunk: StreamingChunk(text: toolText, index: 0, metadata: [:]))
            listener.onComplete(usage: perTurnUsage)
        }
    }

    func fetchModelId() -> String { "tool-model" }
    func fetchAttributes() -> [String: String] { [:] }
    func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "tool-model", attributes: [:]) }
    func cancel() {}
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

private func buildKernel(_ connector: any ChatCompletionConnector, plugin: Plugin? = nil) throws -> CortexKernel {
    let builder = CortexKernel.builder().withChatCompletion(connector)
    if let plugin { _ = try builder.withPlugin(plugin) }
    return try builder.build()
}

// MARK: - TokenUsage

@Suite("TokenUsage")
struct TokenUsageTests {

    @Test("addition accumulates prompt and completion tokens")
    func addition() {
        let a = TokenUsage(promptTokens: 10, completionTokens: 5, totalTokens: 15)
        let b = TokenUsage(promptTokens: 20, completionTokens: 15, totalTokens: 35)
        let sum = a + b
        #expect(sum.promptTokens == 30)
        #expect(sum.completionTokens == 20)
        #expect(sum.totalTokens == 50)
    }

    @Test("totalTokens is sum of prompt and completion")
    func totalTokens() {
        let u = TokenUsage(promptTokens: 100, completionTokens: 50, totalTokens: 150)
        #expect(u.totalTokens == 150)
    }
}

// MARK: - AgentDiagnostics present on every invoke

@Suite("AgentDiagnostics on invoke")
struct AgentDiagnosticsInvokeTests {

    @Test("invoke returns diagnostics")
    func diagnosticsPresent() throws {
        let agent = ChatCompletionAgent(kernel: try buildKernel(FixedConnector()))
        let response = try agent.invoke(userMessage: "hello")
        #expect(response.diagnostics != nil)
    }

    @Test("diagnostics usage reflects connector report")
    func usageFromConnector() throws {
        let usage = TokenUsage(promptTokens: 12, completionTokens: 6, totalTokens: 18)
        let agent = ChatCompletionAgent(kernel: try buildKernel(FixedConnector(usage: usage)))
        let diag = try agent.invoke(userMessage: "hello").diagnostics!
        #expect(diag.usage?.promptTokens == 12)
        #expect(diag.usage?.completionTokens == 6)
        #expect(diag.usage?.totalTokens == 18)
    }

    @Test("diagnostics usage is nil when connector omits it")
    func usageNilWhenAbsent() throws {
        let agent = ChatCompletionAgent(kernel: try buildKernel(FixedConnector(usage: nil)))
        #expect(try agent.invoke(userMessage: "hi").diagnostics!.usage == nil)
    }

    @Test("diagnostics thinking propagated from connector")
    func thinkingPropagated() throws {
        let connector = FixedConnector(thinking: "Let me reason...")
        let agent = ChatCompletionAgent(kernel: try buildKernel(connector))
        #expect(try agent.invoke(userMessage: "think").diagnostics!.thinking == "Let me reason...")
    }

    @Test("diagnostics thinking is nil when connector omits it")
    func thinkingNilWhenAbsent() throws {
        let agent = ChatCompletionAgent(kernel: try buildKernel(FixedConnector()))
        #expect(try agent.invoke(userMessage: "hi").diagnostics!.thinking == nil)
    }

    @Test("modelId derived from fetchModelInfo")
    func modelIdFromInfo() throws {
        let connector = FixedConnector(modelId: "gemma-3n")
        let agent = ChatCompletionAgent(kernel: try buildKernel(connector))
        let response = try agent.invoke(userMessage: "hello")
        #expect(response.modelId == "gemma-3n")
        #expect(response.diagnostics?.modelInfo?.modelId == "gemma-3n")
    }
}

// MARK: - Timings

@Suite("ExecutionTimings")
struct ExecutionTimingsTests {

    @Test("timings totalMs is non-negative")
    func totalMsNonNegative() throws {
        let agent = ChatCompletionAgent(kernel: try buildKernel(FixedConnector()))
        let timings = try agent.invoke(userMessage: "hi").diagnostics!.timings!
        #expect(timings.totalMs >= 0)
    }

    @Test("plain invoke has iterationCount of 1")
    func plainIterationCount() throws {
        let agent = ChatCompletionAgent(kernel: try buildKernel(FixedConnector()))
        #expect(try agent.invoke(userMessage: "hi").diagnostics!.timings!.iterationCount == 1)
    }
}

// MARK: - Tool-call loop diagnostics

@Suite("Tool-call loop diagnostics")
struct ToolLoopDiagnosticsTests {

    @Test("tool calls populated after loop")
    func toolCallsPopulated() throws {
        let connector = ToolThenTextConnector()
        let agent = ChatCompletionAgent(kernel: try buildKernel(connector, plugin: makeEchoPlugin()))
        let diag = try agent.invoke(userMessage: "trigger").diagnostics!
        #expect(diag.toolCalls.count == 1)
        #expect(diag.toolCalls[0].call.name == "echo.echo")
        #expect(diag.toolCalls[0].result == "hello")
    }

    @Test("usage accumulates across tool iterations")
    func usageAccumulates() throws {
        let perTurn = TokenUsage(promptTokens: 10, completionTokens: 5, totalTokens: 15)
        let connector = ToolThenTextConnector(perTurnUsage: perTurn)
        let agent = ChatCompletionAgent(kernel: try buildKernel(connector, plugin: makeEchoPlugin()))
        let diag = try agent.invoke(userMessage: "trigger").diagnostics!
        #expect(diag.usage?.promptTokens == 20)
        #expect(diag.usage?.completionTokens == 10)
    }

    @Test("iteration count equals tool turns plus final answer turn")
    func iterationCount() throws {
        let connector = ToolThenTextConnector()
        let agent = ChatCompletionAgent(kernel: try buildKernel(connector, plugin: makeEchoPlugin()))
        let diag = try agent.invoke(userMessage: "trigger").diagnostics!
        #expect(diag.timings?.iterationCount == 2)
    }
}

// MARK: - ModelInfo (replaces ModelInfo)

@Suite("ModelInfo")
struct ModelInfoTests {

    @Test("ModelInfo stores modelId and attributes")
    func modelInfoFields() {
        let info = ModelInfo(modelId: "gemma-3-2b", displayName: "Gemma 3 2B", attributes: ["backend": "on-device"])
        #expect(info.modelId == "gemma-3-2b")
        #expect(info.displayName == "Gemma 3 2B")
        #expect(info.attributes["backend"] == "on-device")
    }

    @Test("AgentDiagnostics modelInfo is nil by default")
    func modelInfoNilByDefault() {
        #expect(AgentDiagnostics().modelInfo == nil)
    }

    @Test("AgentDiagnostics modelInfo can be set")
    func modelInfoSet() {
        let info = ModelInfo(modelId: "gemma-3-2b", attributes: ["connector": "litert"])
        let diag = AgentDiagnostics(modelInfo: info)
        #expect(diag.modelInfo?.modelId == "gemma-3-2b")
        #expect(diag.modelInfo?.attributes["connector"] == "litert")
    }
}
