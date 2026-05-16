import CortexKernel
import Foundation
import Observation

@MainActor
@Observable
final class DefaultChatRepository: ChatRepository {
    static let defaultInstructions = "You are a helpful assistant."

    private(set) var messages: [ConversationMessage] = []
    private(set) var isLoading = false
    private(set) var error: String?
    private(set) var instructions: String = defaultInstructions
    private(set) var selectedTemplate: PromptTemplateSummary?
    private(set) var templateVariables: [String: String] = [:]
    private(set) var activeTemplate: PromptTemplateSummary?

    private(set) var isStreamingEnabled: Bool = true

    private let kernel: CortexKernel
    private let connector: StubConnector
    private var agent: ChatCompletionAgent
    private var lastModelId: String? = StubConnector.modelId
    private var disabledPlugins = Set<String>()
    private var streamingTask: Task<Void, Never>?

    init(kernel: CortexKernel, connector: StubConnector) {
        self.kernel = kernel
        self.connector = connector
        self.agent = ChatCompletionAgent(kernel: kernel, instructions: Self.defaultInstructions)
    }

    func sendMessage(_ text: String) async {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, !isLoading else { return }

        let prompt = resolvePrompt(userText: trimmed)
        guard !prompt.isEmpty else { return }

        isLoading = true
        error = nil
        messages.append(ConversationMessage(role: .user, text: prompt))

        if isStreamingEnabled {
            await sendMessageStreaming(prompt)
        } else {
            await sendMessageBlocking(prompt)
        }
    }

    func stopGeneration() {
        streamingTask?.cancel()
        streamingTask = nil
    }

    func setStreamingEnabled(_ enabled: Bool) {
        isStreamingEnabled = enabled
    }

    private func sendMessageBlocking(_ prompt: String) async {
        do {
            try await Task.sleep(nanoseconds: 700_000_000)
            let response = try agent.invoke(prompt)
            lastModelId = response.modelId
            messages.append(ConversationMessage(role: .assistant, text: response.text))
        } catch {
            let message = error.localizedDescription
            messages.append(ConversationMessage(role: .assistant, text: "Error: \(message)", isError: true))
            self.error = message
        }
        isLoading = false
    }

    private func sendMessageStreaming(_ prompt: String) async {
        let streamingId = UUID()
        messages.append(ConversationMessage(id: streamingId, role: .assistant, text: "", isStreaming: true))

        let task = Task { [weak self] in
            guard let self else { return }
            do {
                let stream = try self.agent.invokeStreaming(prompt)
                for try await chunk in stream {
                    guard !Task.isCancelled else { break }
                    guard let idx = self.messages.firstIndex(where: { $0.id == streamingId }) else { continue }
                    if !chunk.isFinal {
                        self.messages[idx] = ConversationMessage(
                            id: streamingId,
                            role: .assistant,
                            text: self.messages[idx].text + chunk.textDelta,
                            isStreaming: true
                        )
                    } else {
                        self.lastModelId = chunk.modelId
                        self.messages[idx] = ConversationMessage(
                            id: streamingId,
                            role: .assistant,
                            text: self.messages[idx].text,
                            isStreaming: false
                        )
                    }
                }
            } catch {
                if let idx = self.messages.firstIndex(where: { $0.id == streamingId }) {
                    let existing = self.messages[idx].text
                    self.messages[idx] = ConversationMessage(
                        id: streamingId,
                        role: .assistant,
                        text: existing.isEmpty ? "Error: \(error.localizedDescription)" : existing,
                        isError: existing.isEmpty,
                        isStreaming: false
                    )
                    if existing.isEmpty { self.error = error.localizedDescription }
                }
            }
            self.isLoading = false
            self.streamingTask = nil
        }
        streamingTask = task
        await task.value
    }

    func clear() {
        agent = ChatCompletionAgent(kernel: kernel, instructions: instructions)
        messages = []
        error = nil
    }

    func updateInstructions(_ text: String) {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        instructions = trimmed.isEmpty ? Self.defaultInstructions : trimmed
        clear()
    }

    func getModelInfo() -> ModelInfo {
        ModelInfo(
            connectorName: StubConnector.connectorName,
            modelId: lastModelId ?? StubConnector.modelId,
            turnCount: messages.filter { $0.role == .assistant && !$0.isError }.count
        )
    }

    func dismissError() {
        error = nil
    }

    func getAvailableTemplates() -> [PromptTemplateSummary] {
        BuiltInTemplates.all
    }

    func getSelectedTemplate() -> PromptTemplateSummary? {
        selectedTemplate
    }

    func selectTemplate(_ templateId: String?) {
        guard let templateId else {
            selectedTemplate = nil
            templateVariables = [:]
            return
        }
        guard let summary = BuiltInTemplates.all.first(where: { $0.templateId == templateId }) else {
            return
        }
        selectedTemplate = summary
        templateVariables = Dictionary(uniqueKeysWithValues: summary.variableNames.map { ($0, "") })
    }

    func updateTemplateVariables(_ values: [String: String]) -> RenderedTemplatePreview {
        templateVariables.merge(values) { _, new in new }
        return renderSelectedTemplatePreview()
    }

    func renderSelectedTemplatePreview() -> RenderedTemplatePreview {
        guard let selection = selectedTemplate,
              let kernelTemplate = BuiltInTemplates.kernelTemplate(id: selection.templateId) else {
            return RenderedTemplatePreview(text: "", hasUnresolvedPlaceholders: false)
        }
        return renderKernelTemplate(kernelTemplate, variables: templateVariables)
    }

    @discardableResult
    func applyActiveTemplate() throws -> RenderedTemplatePreview {
        guard let selection = selectedTemplate else {
            throw NSError(
                domain: "ChatRepository",
                code: 2,
                userInfo: [NSLocalizedDescriptionKey: "No template selected"]
            )
        }
        let missing = selection.variableNames.filter {
            templateVariables[$0, default: ""].trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        }
        if !missing.isEmpty {
            throw NSError(
                domain: "ChatRepository",
                code: 3,
                userInfo: [
                    NSLocalizedDescriptionKey:
                        "Fill all template variables before applying: \(missing.joined(separator: ", "))",
                ]
            )
        }
        let preview = renderSelectedTemplatePreview()
        activeTemplate = selectedTemplate
        return preview
    }

    func getPlugins() -> [PluginSummary] {
        kernel.plugins.allPlugins.map { plugin in
            let functions = kernel.plugins.allFunctions
                .filter { $0.pluginName == plugin.name }
                .map { meta in
                    FunctionSummary(
                        name: meta.name,
                        description: meta.description,
                        parameters: meta.parameters.map { param in
                            FunctionParameter(
                                name: param.name,
                                description: param.description,
                                isRequired: param.isRequired
                            )
                        }
                    )
                }
            return PluginSummary(
                name: plugin.name,
                description: plugin.description,
                isEnabled: !disabledPlugins.contains(plugin.name),
                functions: functions
            )
        }
    }

    func setPluginEnabled(pluginName: String, enabled: Bool) {
        if enabled {
            disabledPlugins.remove(pluginName)
        } else {
            disabledPlugins.insert(pluginName)
        }
    }

    func invokePluginFunction(
        pluginName: String,
        functionName: String,
        arguments: [String: String]
    ) async -> FunctionInvocationResult {
        if disabledPlugins.contains(pluginName) {
            return FunctionInvocationResult(
                success: false,
                value: nil,
                errorMessage: "Plugin \"\(pluginName)\" is disabled"
            )
        }
        guard kernel.plugins.getFunction(pluginName: pluginName, functionName: functionName) != nil else {
            return FunctionInvocationResult(
                success: false,
                value: nil,
                errorMessage: "Function not found: \(pluginName).\(functionName)"
            )
        }
        let fn = kernel.plugins.getFunction(pluginName: pluginName, functionName: functionName)!
        let missing = fn.metadata.parameters
            .filter(\.isRequired)
            .map(\.name)
            .filter { arguments[$0]?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty != false }
        if !missing.isEmpty {
            return FunctionInvocationResult(
                success: false,
                value: nil,
                errorMessage: "Missing required parameters: \(missing.joined(separator: ", "))"
            )
        }
        do {
            let result = try kernel.invokeFunction(pluginName, functionName, arguments: arguments)
            switch result {
            case .success(let value):
                return FunctionInvocationResult(success: true, value: value, errorMessage: nil)
            case .failure(let message):
                return FunctionInvocationResult(success: false, value: nil, errorMessage: message)
            }
        } catch let error as PluginNotFoundError {
            return FunctionInvocationResult(success: false, value: nil, errorMessage: error.localizedDescription)
        } catch let error as FunctionNotFoundError {
            return FunctionInvocationResult(success: false, value: nil, errorMessage: error.localizedDescription)
        } catch let error as FunctionInvocationError {
            return FunctionInvocationResult(success: false, value: nil, errorMessage: error.message)
        } catch {
            return FunctionInvocationResult(success: false, value: nil, errorMessage: error.localizedDescription)
        }
    }

    private func resolvePrompt(userText: String) -> String {
        guard let active = activeTemplate,
              let kernelTemplate = BuiltInTemplates.kernelTemplate(id: active.templateId) else {
            return userText
        }
        var vars = templateVariables
        for key in kernelTemplate.variables where vars[key, default: ""].isEmpty && chatVariableKeys.contains(key) {
            vars[key] = userText
        }
        var rendered = renderKernelTemplate(kernelTemplate, variables: vars)
        if rendered.hasUnresolvedPlaceholders, !userText.isEmpty {
            let text = rendered.text.replacingOccurrences(
                of: #"\{\{\w+\}\}"#,
                with: userText,
                options: .regularExpression
            )
            let stillUnresolved = text.range(of: #"\{\{\w+\}\}"#, options: .regularExpression) != nil
            rendered = RenderedTemplatePreview(text: text, hasUnresolvedPlaceholders: stillUnresolved)
        }
        return rendered.text
    }

    private func renderKernelTemplate(
        _ template: KernelPromptTemplate,
        variables: [String: String]
    ) -> RenderedTemplatePreview {
        let text = template.render(variables)
        let hasUnresolved = placeholderRegex.firstMatch(
            in: text,
            range: NSRange(text.startIndex..., in: text)
        ) != nil
        return RenderedTemplatePreview(text: text, hasUnresolvedPlaceholders: hasUnresolved)
    }

    private let chatVariableKeys: Set<String> = ["text", "input", "message", "code"]
    private let placeholderRegex = try! NSRegularExpression(pattern: #"\{\{\w+\}\}"#)
}
