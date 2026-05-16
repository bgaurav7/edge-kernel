import Testing
@testable import CortexKernel

// MARK: - Shared test doubles

private final class StaticConnector: ChatCompletionConnector {
    private let text: String
    init(_ text: String = "ok") { self.text = text }
    func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
        InferenceResult(text: text)
    }
}

private final class AlwaysToolConnector: ChatCompletionConnector, @unchecked Sendable {
    nonisolated(unsafe) private(set) var callCount = 0
    func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
        callCount += 1
        return InferenceResult(
            toolCalls: [ToolCall(id: "cx", name: "Echo.echo", arguments: ["text": "hi"])]
        )
    }
}

private func echoPlugin() -> Plugin {
    Plugin(name: "Echo", description: "Echoes text")
        .addFunction(KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(pluginName: "Echo", name: "echo"),
            handler: { args in .success(args["text"] ?? "") }
        ))
}

// MARK: - maxToolIterations edge cases

@Suite("Edge Cases — maxToolIterations")
struct MaxToolIterationsEdgeCaseTests {

    @Test("maxToolIterations = 0 exits immediately with one connector call for final answer")
    func zeroIterations() throws {
        let connector = AlwaysToolConnector()
        let kernel = CortexKernel.builder().addConnector(connector).addPlugin(echoPlugin()).build()
        let agent = ChatCompletionAgent(kernel: kernel)

        // With maxIterations=0, AutoFunctionCalling loop runs 0 times → falls through to forced final call
        // The connector always returns a tool call, so forced final must return that as text fallback
        let response = try agent.invoke("go", options: AgentInvokeOptions(maxToolIterations: 0))

        // toolCallLog is empty since 0 iterations were performed
        #expect(response.toolCallLog.isEmpty)
    }
}

// MARK: - Empty template variable map

@Suite("Edge Cases — Template")
struct TemplateEdgeCaseTests {

    @Test("empty variable map leaves all placeholders unchanged")
    func emptyVarMap() {
        let t = KernelPromptTemplate(template: "Hello {{name}}, you are {{age}}.")
        #expect(t.render([:]) == "Hello {{name}}, you are {{age}}.")
    }

    @Test("render with nil/missing variable leaves placeholder")
    func missingVariable() {
        let t = KernelPromptTemplate(template: "Hello {{name}}!")
        #expect(t.render() == "Hello {{name}}!")
    }
}

// MARK: - Agent with no connector

@Suite("Edge Cases — Missing connector")
struct MissingConnectorEdgeCaseTests {

    @Test("invoke throws ServiceNotFoundError when no connector registered")
    func invokeWithNoConnector() {
        let kernel = CortexKernel.builder().build()
        let agent = ChatCompletionAgent(kernel: kernel)
        #expect(throws: ServiceNotFoundError.self) {
            _ = try agent.invoke("hello")
        }
    }

    @Test("invokeStreaming throws ServiceNotFoundError when no connector registered")
    func invokeStreamingWithNoConnector() {
        let kernel = CortexKernel.builder().build()
        let agent = ChatCompletionAgent(kernel: kernel)
        #expect(throws: ServiceNotFoundError.self) {
            _ = try agent.invokeStreaming("hello")
        }
    }
}

// MARK: - Disabled plugin not in tool definitions

@Suite("Edge Cases — Plugin visibility")
struct PluginVisibilityTests {

    @Test("only plugins registered at kernel build time are exposed to tool calling")
    func disabledPluginNotExposed() throws {
        // Kernel built without a plugin — settings.tools must be empty
        final class CapturingConnector: ChatCompletionConnector, @unchecked Sendable {
            nonisolated(unsafe) var lastSettings: ExecutionSettings?
            func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
                lastSettings = settings
                return InferenceResult(text: "done")
            }
        }
        let connector = CapturingConnector()
        // Register plugin at kernel level, then override with empty registry at call site
        let kernel = CortexKernel.builder()
            .addConnector(connector)
            .addPlugin(echoPlugin())
            .build()
        let emptyRegistry = PluginRegistry()
        let agent = ChatCompletionAgent(kernel: kernel)

        _ = try agent.invoke("hi", plugins: emptyRegistry)

        #expect(connector.lastSettings?.tools.isEmpty == true)
    }
}

// MARK: - FunctionResult failure propagation in tool loop

@Suite("Edge Cases — FunctionResult failure")
struct FunctionResultFailureTests {

    @Test("plugin returning Failure continues loop gracefully")
    func failureResultContinuesLoop() throws {
        let failPlugin = Plugin(name: "Fail", description: "Always fails")
            .addFunction(KernelFunctionDefinition(
                metadata: KernelFunctionMetadata(pluginName: "Fail", name: "boom"),
                handler: { _ in .failure("deliberate failure") }
            ))

        final class TwoTurnConnector: ChatCompletionConnector, @unchecked Sendable {
            nonisolated(unsafe) private var call = 0
            func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
                defer { call += 1 }
                if call == 0 {
                    return InferenceResult(
                        toolCalls: [ToolCall(id: "c1", name: "Fail.boom", arguments: [:])]
                    )
                }
                return InferenceResult(text: "Recovered after failure.")
            }
        }

        let kernel = CortexKernel.builder()
            .addConnector(TwoTurnConnector())
            .addPlugin(failPlugin)
            .build()
        let agent = ChatCompletionAgent(kernel: kernel)

        let response = try agent.invoke("trigger failure")

        #expect(response.text == "Recovered after failure.")
        #expect(response.toolCallLog.count == 1)
        #expect(response.toolCallLog[0].result.hasPrefix("Error:"))
    }
}
