import CortexKernelCore

import Testing
@testable import CortexKernel

private final class EchoConnector: ChatCompletionConnector, @unchecked Sendable {
    nonisolated(unsafe) var lastMessage = ""
    func runCompletion(history: [ChatMessage], settings: ExecutionSettings) -> InferenceResult {
        lastMessage = history.last?.textContent ?? ""
        return makeInferenceResult(text: "echo: \(lastMessage)")
    }
    func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: StreamingListener) {
        lastMessage = history.last?.textContent ?? ""
        listener.onChunk(chunk: StreamingChunk(text: "echo: \(lastMessage)", index: 0, metadata: [:]))
        listener.onComplete(usage: nil)
    }
    func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "echo", attributes: [:]) }
    func fetchModelId() -> String { "echo" }
    func fetchAttributes() -> [String: String] { [:] }
    func cancel() {}
}

private final class SettingsCapturingConnector: ChatCompletionConnector, @unchecked Sendable {
    nonisolated(unsafe) var lastSettings: ExecutionSettings?
    func runCompletion(history: [ChatMessage], settings: ExecutionSettings) -> InferenceResult {
        lastSettings = settings
        return makeInferenceResult(text: "ok")
    }
    func runCompletionStreaming(history: [ChatMessage], settings: ExecutionSettings, listener: StreamingListener) {
        lastSettings = settings
        listener.onChunk(chunk: StreamingChunk(text: "ok", index: 0, metadata: [:]))
        listener.onComplete(usage: nil)
    }
    func fetchModelInfo() -> ModelInfo { ModelInfo(modelId: "capture", attributes: [:]) }
    func fetchModelId() -> String { "capture" }
    func fetchAttributes() -> [String: String] { [:] }
    func cancel() {}
}

@Suite("KernelPromptTemplate")
struct TemplateTests {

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

    @Test("from factory creates template with default name")
    func fromFactory() {
        let t = KernelPromptTemplate.from("Hello {{name}}")
        #expect(t.template == "Hello {{name}}")
        #expect(t.name == "Template")
    }

    @Test("from factory renders correctly")
    func fromFactoryRenders() {
        let t = KernelPromptTemplate.from("Greet {{name}}")
        #expect(t.render(["name": "Alice"]) == "Greet Alice")
    }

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

    @Test("unknown plugin returns Plugin not found — missingVariables lists keys")
    func missingVariablesParity() {
        let t = KernelPromptTemplate(template: "Hello {{name}}!")
        #expect(t.missingVariables([:]) == ["name"])
    }

    @Test("validate throws TemplateValidationError with missing keys")
    func validateThrows() {
        let t = KernelPromptTemplate(template: "Hi {{name}}, age {{age}}")
        #expect(throws: TemplateValidationError.self) {
            try t.validate(["name": "Ada"])
        }
    }

    @Test("renderStrict renders when all variables provided")
    func renderStrictSuccess() throws {
        let t = KernelPromptTemplate(template: "Hi {{name}}!")
        #expect(try t.renderStrict(["name": "Bob"]) == "Hi Bob!")
    }

    @Test("renderStrict throws when variables missing")
    func renderStrictThrows() {
        let t = KernelPromptTemplate(template: "Hi {{name}}!")
        #expect(throws: TemplateValidationError.self) {
            try t.renderStrict([:])
        }
    }

    @Test("agent invoke with template sends rendered prompt")
    func agentInvokeRendered() throws {
        let connector = EchoConnector()
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel)
        let template = KernelPromptTemplate(name: "Summarize", template: "Summarize: {{text}}")
        _ = try agent.invoke(template: template, variables: ["text": "hello world"])
        #expect(connector.lastMessage == "Summarize: hello world")
    }

    @Test("agent invoke with template returns response from connector")
    func agentInvokeResponse() throws {
        let connector = EchoConnector()
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel)
        let template = KernelPromptTemplate(template: "Ping {{x}}")
        let response = try agent.invoke(template: template, variables: ["x": "!"])
        #expect(response.text == "echo: Ping !")
    }

    @Test("agent invoke with template uses default empty variables")
    func agentInvokeDefaultVars() throws {
        let connector = EchoConnector()
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel)
        let template = KernelPromptTemplate(template: "Hello {{name}}")
        _ = try agent.invoke(template: template)
        #expect(connector.lastMessage == "Hello {{name}}")
    }

    @Test("agent invoke with template respects invoke options")
    func agentInvokeRespectsOptions() throws {
        let connector = SettingsCapturingConnector()
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
        let agent = ChatCompletionAgent(kernel: kernel)
        let template = KernelPromptTemplate(template: "Test")
        let options = AgentInvokeOptions(executionSettings: makeExecutionSettings(maxTokens: 128))

        _ = try agent.invoke(template: template, options: options)

        #expect(connector.lastSettings?.maxTokens == 128)
    }

    @Test("template to agent response")
    func templateToAgentResponse() throws {
        let connector = EchoConnector()
        let kernel = try CortexKernel.builder().withChatCompletion(connector).build()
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

@Suite("PromptVariable")
struct PromptVariableTests {

    @Test("stores name description and default")
    func fields() {
        let v = PromptVariable(name: "text", description: "Input text", defaultValue: "sample")
        #expect(v.name == "text")
        #expect(v.description == "Input text")
        #expect(v.defaultValue == "sample")
    }

    @Test("defaults description empty, defaultValue nil, isRequired true")
    func defaults() {
        let v = PromptVariable(name: "x")
        #expect(v.description == "")
        #expect(v.defaultValue == nil)
        #expect(v.isRequired == true)
    }
}
