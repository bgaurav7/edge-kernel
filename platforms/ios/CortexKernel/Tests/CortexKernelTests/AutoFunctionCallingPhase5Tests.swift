import Testing
@testable import CortexKernel

// MARK: - Test doubles

/// Returns each scripted InferenceResult in sequence.
private final class ScriptedConnector: ChatCompletionConnector, @unchecked Sendable {
    private let turns: [InferenceResult]
    nonisolated(unsafe) private(set) var callCount = 0
    nonisolated(unsafe) private(set) var capturedSettings: [ExecutionSettings] = []

    init(_ turns: InferenceResult...) {
        self.turns = turns
    }

    func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
        capturedSettings.append(settings)
        defer { callCount += 1 }
        return turns[callCount]
    }
}

private func weatherPlugin() -> Plugin {
    Plugin(name: "Weather", description: "Provides weather data")
        .addFunction(KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(
                pluginName: "Weather",
                name: "getForecast",
                description: "Returns weather for a city",
                parameters: [KernelParameterMetadata(name: "city", description: "City name")]
            ),
            handler: { args in .success("Sunny, 30°C in \(args["city"] ?? "unknown")") }
        ))
}

private func calcPlugin() -> Plugin {
    Plugin(name: "Calc", description: "Simple arithmetic")
        .addFunction(KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(
                pluginName: "Calc",
                name: "add",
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
}

private func buildKernel(
    _ connector: any ChatCompletionConnector,
    plugin: Plugin? = nil
) -> CortexKernel {
    let b = CortexKernel.builder().addConnector(connector)
    if let plugin { b.addPlugin(plugin) }
    return b.build()
}

// MARK: - Single tool call

@Suite("Phase 5 — Single tool call")
struct AutoFunctionCallingSingleTests {

    @Test("model requests function, result injected, final text returned")
    func singleToolCall() throws {
        let connector = ScriptedConnector(
            InferenceResult(toolCalls: [ToolCall(id: "c1", name: "Weather.getForecast", arguments: ["city": "Mumbai"])]),
            InferenceResult(text: "It is Sunny, 30°C in Mumbai.")
        )
        let agent = ChatCompletionAgent(
            kernel: buildKernel(connector, plugin: weatherPlugin()),
            instructions: "You are a weather assistant."
        )

        let response = try agent.invoke("What is the weather in Mumbai?")

        #expect(response.text == "It is Sunny, 30°C in Mumbai.")
        #expect(response.toolCallLog.count == 1)
        #expect(response.toolCallLog[0].call.name == "Weather.getForecast")
        #expect(response.toolCallLog[0].result == "Sunny, 30°C in Mumbai")
    }

    @Test("tool schemas injected into ExecutionSettings when plugins registered")
    func toolSchemasInjected() throws {
        let connector = ScriptedConnector(InferenceResult(text: "No tools needed."))
        let agent = ChatCompletionAgent(kernel: buildKernel(connector, plugin: weatherPlugin()))

        _ = try agent.invoke("Hello")

        let settings = connector.capturedSettings.first!
        #expect(settings.tools.count == 1)
        #expect(settings.tools[0].name == "Weather.getForecast")
        #expect(settings.tools[0].parameters.count == 1)
        #expect(settings.tools[0].parameters[0].name == "city")
    }

    @Test("no tool schemas sent when no plugins registered")
    func noSchemasWithoutPlugins() throws {
        let connector = ScriptedConnector(InferenceResult(text: "Hello!"))
        let agent = ChatCompletionAgent(kernel: buildKernel(connector))

        _ = try agent.invoke("Hello")

        #expect(connector.capturedSettings.first!.tools.isEmpty)
    }

    @Test("toolCallLog empty when model returns text directly")
    func toolCallLogEmptyWhenNoTools() throws {
        let connector = ScriptedConnector(InferenceResult(text: "No tools needed."))
        let agent = ChatCompletionAgent(kernel: buildKernel(connector, plugin: weatherPlugin()))

        let response = try agent.invoke("How are you?")

        #expect(response.toolCallLog.isEmpty)
        #expect(response.text == "No tools needed.")
    }
}

// MARK: - Multi-step tool calls

@Suite("Phase 5 — Multi-step tool calls")
struct AutoFunctionCallingMultiStepTests {

    @Test("two sequential tool calls before final answer")
    func multiStep() throws {
        let connector = ScriptedConnector(
            InferenceResult(toolCalls: [ToolCall(id: "c1", name: "Weather.getForecast", arguments: ["city": "Delhi"])]),
            InferenceResult(toolCalls: [ToolCall(id: "c2", name: "Weather.getForecast", arguments: ["city": "Bangalore"])]),
            InferenceResult(text: "Delhi: Sunny; Bangalore: Cloudy.")
        )
        let agent = ChatCompletionAgent(kernel: buildKernel(connector, plugin: weatherPlugin()))

        let response = try agent.invoke("Compare weather in Delhi and Bangalore.")

        #expect(response.text == "Delhi: Sunny; Bangalore: Cloudy.")
        #expect(response.toolCallLog.count == 2)
        #expect(response.toolCallLog[0].call.arguments["city"] == "Delhi")
        #expect(response.toolCallLog[1].call.arguments["city"] == "Bangalore")
        #expect(connector.callCount == 3)
    }

    @Test("parallel tool calls — multiple calls in single turn")
    func parallelToolCalls() throws {
        let connector = ScriptedConnector(
            InferenceResult(toolCalls: [
                ToolCall(id: "c1", name: "Calc.add", arguments: ["a": "2", "b": "3"]),
                ToolCall(id: "c2", name: "Calc.add", arguments: ["a": "10", "b": "20"]),
            ]),
            InferenceResult(text: "First sum is 5.0, second sum is 30.0.")
        )
        let agent = ChatCompletionAgent(kernel: buildKernel(connector, plugin: calcPlugin()))

        let response = try agent.invoke("Add 2+3 and 10+20.")

        #expect(response.text == "First sum is 5.0, second sum is 30.0.")
        #expect(response.toolCallLog.count == 2)
        #expect(response.toolCallLog[0].result == "5.0")
        #expect(response.toolCallLog[1].result == "30.0")
    }
}

// MARK: - Iteration limit

@Suite("Phase 5 — Iteration limit")
struct AutoFunctionCallingIterationLimitTests {

    @Test("forces final call without tools when maxIterations reached")
    func iterationLimitEnforced() throws {
        let infiniteTool = InferenceResult(
            toolCalls: [ToolCall(id: "cx", name: "Weather.getForecast", arguments: ["city": "X"])]
        )
        // 2 tool rounds + 1 forced final = 3 total connector calls
        let connector = ScriptedConnector(
            infiniteTool,
            infiniteTool,
            InferenceResult(text: "Forced final response.")
        )
        let agent = ChatCompletionAgent(kernel: buildKernel(connector, plugin: weatherPlugin()))

        let response = try agent.invoke(
            "Loop forever.",
            options: AgentInvokeOptions(maxToolIterations: 2)
        )

        #expect(response.text == "Forced final response.")
        #expect(response.toolCallLog.count == 2)
        #expect(connector.callCount == 3)
        // Final forced call must NOT carry tool schemas
        #expect(connector.capturedSettings.last!.tools.isEmpty)
    }

    @Test("AutoFunctionCalling defaultMaxIterations is 10")
    func defaultMaxIterations() {
        #expect(AutoFunctionCalling.defaultMaxIterations == 10)
    }

    @Test("AutoFunctionCalling custom maxIterations respected")
    func customMaxIterations() {
        let afc = AutoFunctionCalling(maxIterations: 3)
        #expect(afc.maxIterations == 3)
    }
}

// MARK: - Unknown function graceful fallback

@Suite("Phase 5 — Unknown function fallback")
struct AutoFunctionCallingUnknownFunctionTests {

    @Test("unknown function call recorded as error result and loop continues")
    func unknownFunctionError() throws {
        let connector = ScriptedConnector(
            InferenceResult(toolCalls: [ToolCall(id: "c1", name: "Ghost.noSuchFn", arguments: [:])]),
            InferenceResult(text: "I could not find that function.")
        )
        let agent = ChatCompletionAgent(kernel: buildKernel(connector, plugin: weatherPlugin()))

        let response = try agent.invoke("Call a function that doesn't exist.")

        #expect(response.text == "I could not find that function.")
        #expect(response.toolCallLog.count == 1)
        #expect(response.toolCallLog[0].result.hasPrefix("Error:"))
    }
}

// MARK: - Full Phase 5 flow

@Suite("Phase 5 — Full flow")
struct AutoFunctionCallingFullFlowTests {

    @Test("full Phase 5 flow — kernel with plugin auto-calls Weather getForecast")
    func fullFlow() throws {
        let connector = ScriptedConnector(
            InferenceResult(toolCalls: [ToolCall(id: "id1", name: "Weather.getForecast", arguments: ["city": "Mumbai"])]),
            InferenceResult(text: "The weather in Mumbai is Sunny, 30°C.")
        )
        let agent = ChatCompletionAgent(
            kernel: buildKernel(connector, plugin: weatherPlugin()),
            instructions: "You are a helpful weather assistant."
        )

        let response = try agent.invoke("What is the weather in Mumbai?")

        #expect(response.text == "The weather in Mumbai is Sunny, 30°C.")
        #expect(response.toolCallLog.count == 1)
        #expect(response.toolCallLog[0].call.name == "Weather.getForecast")
        #expect(response.toolCallLog[0].call.arguments["city"] == "Mumbai")
        #expect(response.toolCallLog[0].result == "Sunny, 30°C in Mumbai")
    }
}
