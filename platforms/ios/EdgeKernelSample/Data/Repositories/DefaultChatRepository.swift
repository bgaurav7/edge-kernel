import EdgeKernelCoreKit

import EdgeKernel
import EdgeKernelMemoryKit
import Foundation
import SampleKit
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
    private(set) var executionPreferences = ExecutionPreferences()
    private(set) var latestDiagnostics: AgentDiagnostics?

    private let threads: ChatThreads
    private var kernel: Kernel { threads.current.kernel }
    private var agent: ChatCompletionAgent
    private var lastModelId: String?
    private var disabledPlugins = Set<String>()
    private var streamingTask: Task<Void, Never>?

    init(threads: ChatThreads) {
        self.threads = threads
        self.agent = Self.makeAgent(threads.current, instructions: Self.defaultInstructions)
    }

    private static func makeAgent(_ chat: ChatThread, instructions: String) -> ChatCompletionAgent {
        ChatCompletionAgent(kernel: chat.kernel, instructions: instructions, history: chat.thread.history)
    }

    /// A new conversation: close the old thread and start a clean one.
    private func startNewThread() {
        guard let chat = try? threads.startNew() else {
            error = "Could not start a new conversation."
            return
        }
        agent = Self.makeAgent(chat, instructions: instructions)
    }
func sendMessage(_ text: String) async {
    let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
    guard !trimmed.isEmpty, !isLoading else { return }

    let prompt = resolvePrompt(userText: trimmed)
    guard !prompt.isEmpty else { return }

    isLoading = true
    error = nil
    messages.append(ConversationMessage(role: .user, text: prompt))

    streamingTask = Task {
        if executionPreferences.isStreamingEnabled {
            await sendMessageStreaming(prompt)
        } else {
            await sendMessageBlocking(prompt)
        }
    }
    await streamingTask?.value
}

func sendImage(_ imageData: Data, mimeType: String, prompt: String) async {
    guard !isLoading else { return }
    isLoading = true
    error = nil

    agent.history.addUserImage(imageData: imageData, mimeType: mimeType)

    // Sync local sample messages. Only the UI list gets the prompt text here:
    // sendMessageStreaming/sendMessageBlocking below add it to agent history once via invoke*.
    messages.append(ConversationMessage(role: .user, text: "[Image attached]", imageData: imageData))
    messages.append(ConversationMessage(role: .user, text: prompt))

    streamingTask = Task {
        if executionPreferences.isStreamingEnabled {
            await sendMessageStreaming(prompt)
        } else {
            await sendMessageBlocking(prompt)
        }
    }
    await streamingTask?.value
}

func sendAudio(_ audioData: Data, mimeType: String, prompt: String) async {
    guard !isLoading else { return }
    isLoading = true
    error = nil
    agent.history.addUserAudio(audioData: audioData)
    messages.append(ConversationMessage(role: .user, text: "[Audio attached]"))
    streamingTask = Task {
        if executionPreferences.isStreamingEnabled {
            await sendMessageStreaming(prompt)
        } else {
            await sendMessageBlocking(prompt)
        }
    }
    await streamingTask?.value
}

func generateEmbedding(text: String) async throws -> [Float] {
    try await kernel.generateEmbedding(text: text)
}

    func stopGeneration() {
        // Cancel at the session so blocking runCompletion() calls also stop, and only this chat's.
        threads.cancel()
        streamingTask?.cancel()
        streamingTask = nil
        messages = messages.map { msg in
            msg.isStreaming ? ConversationMessage(
                id: msg.id, role: msg.role, text: msg.text,
                isError: msg.isError, isStreaming: false,
                toolCalls: msg.toolCalls, thinkingContent: msg.thinkingContent
            ) : msg
        }
        isLoading = false
    }

    func setStreamingEnabled(_ enabled: Bool) {
        executionPreferences.isStreamingEnabled = enabled
    }

    func setMaxToolIterations(_ value: Int) {
        executionPreferences.maxToolIterations = value
    }

    func setToolChoiceMode(_ mode: ToolChoiceMode) {
        executionPreferences.toolChoiceMode = mode
    }

    func setJsonModeEnabled(_ enabled: Bool) {
        executionPreferences.isJsonModeEnabled = enabled
    }

    func setShowThinking(_ enabled: Bool) {
        executionPreferences.showThinking = enabled
    }


    func setShowDiagnostics(_ enabled: Bool) {
        executionPreferences.showDiagnostics = enabled
    }

    private func sendMessageBlocking(_ prompt: String) async {
        let started = Date()
        do {
            try agent.validateCapabilities()
            let response = try agent.invoke(
                userMessage: prompt,
                options: invokeOptions(),
                plugins: activePlugins()
            )
            lastModelId = response.modelId
            publishAssistantTurn(
                prompt: prompt,
                rawText: response.text,
                modelId: response.modelId,
                toolLog: response.toolCallLog,
                elapsedMs: Int64(Date().timeIntervalSince(started) * 1000)
            )
        } catch {
            if !Task.isCancelled {
                let message = error.localizedDescription
                messages.append(ConversationMessage(role: .assistant, text: "Error: \(message)", isError: true))
                self.error = message
            }
        }
        isLoading = false
        streamingTask = nil
    }

    private func sendMessageStreaming(_ prompt: String) async {
        let streamingId = UUID()
        messages.append(ConversationMessage(id: streamingId, role: .assistant, text: "", isStreaming: true))
        let started = Date()

        do {
            try agent.validateCapabilities()
            let stream = try agent.invokeStreaming(
                userMessage: prompt,
                options: invokeOptions(),
                plugins: activePlugins()
            )
            for try await chunk in stream {
                guard !Task.isCancelled else { break }
                guard let idx = messages.firstIndex(where: { $0.id == streamingId }) else { continue }
                if !chunk.isFinal {
                    let current = messages[idx]
                    messages[idx] = ConversationMessage(
                        id: streamingId,
                        role: .assistant,
                        text: current.text + chunk.text,
                        isStreaming: true
                    )
                } else {
                    lastModelId = lastModelId
                }
            }
            guard let idx = messages.firstIndex(where: { $0.id == streamingId }) else { return }
            let raw = messages[idx].text
            let elapsed = Int64(Date().timeIntervalSince(started) * 1000)
            let timeline = agent.lastToolCallLog
            let parsed = Self.extractThinking(raw)
            messages[idx] = ConversationMessage(
                id: streamingId,
                role: .assistant,
                text: parsed.visible,
                isStreaming: false,
                toolCalls: timeline,
                thinkingContent: parsed.thinking
            )
            recordDiagnostics(prompt: prompt, text: parsed.visible, timeline: timeline, thinking: parsed.thinking, elapsedMs: elapsed, modelId: lastModelId)
        } catch {
            if !Task.isCancelled, let idx = messages.firstIndex(where: { $0.id == streamingId }) {
                let existing = messages[idx].text
                messages[idx] = ConversationMessage(
                    id: streamingId,
                    role: .assistant,
                    text: existing.isEmpty ? "Error: \(error.localizedDescription)" : existing,
                    isError: existing.isEmpty,
                    isStreaming: false
                )
                if existing.isEmpty { self.error = error.localizedDescription }
            }
        }
        isLoading = false
        streamingTask = nil
    }

    private func publishAssistantTurn(
        prompt: String,
        rawText: String,
        modelId: String?,
        toolLog: [ToolCallRecord],
        elapsedMs: Int64
    ) {
        lastModelId = modelId
        let timeline = toolLog
        let parsed = Self.extractThinking(rawText)
        let usage = TokenUsage(
            promptTokens: Int32(Self.estimateTokens(prompt)),
            completionTokens: Int32(Self.estimateTokens(rawText)),
            totalTokens: Int32(Self.estimateTokens(prompt) + Self.estimateTokens(rawText))
        )
        latestDiagnostics = AgentDiagnostics(
            usage: usage,
            toolCalls: timeline,
            thinking: parsed.thinking,
            timings: ExecutionTimings(totalMs: elapsedMs, iterationCount: 1),
            modelInfo: modelId.map { ModelInfo(modelId: $0, attributes: [:]) }
        )
        messages.append(ConversationMessage(
            role: .assistant,
            text: parsed.visible,
            toolCalls: timeline,
            thinkingContent: parsed.thinking
        ))
    }

    private func recordDiagnostics(
        prompt: String,
        text: String,
        timeline: [ToolCallRecord],
        thinking: String?,
        elapsedMs: Int64,
        modelId: String?
    ) {
        let usage = TokenUsage(
            promptTokens: Int32(Self.estimateTokens(prompt)),
            completionTokens: Int32(Self.estimateTokens(text)),
            totalTokens: Int32(Self.estimateTokens(prompt) + Self.estimateTokens(text))
        )
        latestDiagnostics = AgentDiagnostics(
            usage: usage,
            toolCalls: timeline,
            thinking: thinking,
            timings: ExecutionTimings(totalMs: elapsedMs, iterationCount: 1),
            modelInfo: modelId.map { ModelInfo(modelId: $0, attributes: [:]) }
        )
    }

    func clear() {
        streamingTask?.cancel()
        streamingTask = nil
        startNewThread()
        messages = []
        error = nil
        latestDiagnostics = nil
    }

    func updateInstructions(_ text: String) {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        instructions = trimmed.isEmpty ? Self.defaultInstructions : trimmed
        clear()
    }

    func getModelInfo() -> EdgeKernelCore.ModelInfo {
        if !ModelPathResolver.exists() {
            return EdgeKernelCore.ModelInfo(
                modelId: "model-not-staged",
                attributes: [
                    "error": ModelNotStagedError(relativePath: ModelPathResolver.defaultModelRelative)
                        .localizedDescription,
                    "hint": "Run `make dev i` from the edge-kernel repo to install the LiteRT-LM model.",
                ]
            )
        }
        guard let connector: any ChatCompletionConnector = try? kernel.getRequiredService(ChatCompletionConnector.self) else {
            return EdgeKernelCore.ModelInfo(modelId: lastModelId ?? "unknown", attributes: [:])
        }
        return connector.fetchModelInfo()
    }

    func getLatestDiagnostics() -> AgentDiagnostics? { latestDiagnostics }

    func getToolCallTimeline() -> [ToolCallRecord] {
        latestDiagnostics?.toolCalls ?? messages.last(where: { $0.role == .assistant })?.toolCalls ?? []
    }

    func dismissError() { error = nil }

    func getAvailableTemplates() -> [PromptTemplateSummary] { BuiltInTemplates.all }

    func getSelectedTemplate() -> PromptTemplateSummary? { selectedTemplate }

    func selectTemplate(_ templateId: String?) {
        guard let templateId else {
            selectedTemplate = nil
            templateVariables = [:]
            return
        }
        guard let summary = BuiltInTemplates.all.first(where: { $0.templateId == templateId }) else { return }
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
            throw NSError(domain: "ChatRepository", code: 2, userInfo: [NSLocalizedDescriptionKey: "No template selected"])
        }
        let missing = selection.variableNames.filter {
            templateVariables[$0, default: ""].trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        }
        if !missing.isEmpty {
            throw NSError(
                domain: "ChatRepository",
                code: 3,
                userInfo: [NSLocalizedDescriptionKey: "Fill all template variables: \(missing.joined(separator: ", "))"]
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
                        parameters: meta.parameters.map {
                            FunctionParameter(name: $0.name, description: $0.description, isRequired: $0.isRequired)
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
        if enabled { disabledPlugins.remove(pluginName) } else { disabledPlugins.insert(pluginName) }
    }

    func invokePluginFunction(
        pluginName: String,
        functionName: String,
        arguments: [String: String]
    ) async -> FunctionInvocationResult {
        if disabledPlugins.contains(pluginName) {
            return FunctionInvocationResult(success: false, value: nil, errorMessage: "Plugin \"\(pluginName)\" is disabled")
        }
        guard kernel.plugins.getFunction(pluginName: pluginName, functionName: functionName) != nil else {
            return FunctionInvocationResult(success: false, value: nil, errorMessage: "Function not found")
        }
        let fn = kernel.plugins.getFunction(pluginName: pluginName, functionName: functionName)!
        let missing = fn.metadata.parameters.filter(\.isRequired).map(\.name)
            .filter { arguments[$0]?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty != false }
        if !missing.isEmpty {
            return FunctionInvocationResult(success: false, value: nil, errorMessage: "Missing: \(missing.joined(separator: ", "))")
        }
        do {
            let fn = kernel.plugins.getFunction(pluginName: pluginName, functionName: functionName)
            guard let fn else {
                if kernel.plugins.getPlugin(named: pluginName) == nil {
                    throw PluginNotFoundError(pluginName: pluginName)
                }
                throw FunctionNotFoundError(pluginName: pluginName, functionName: functionName)
            }
            let result = try fn.invoke(arguments: arguments)
            switch result {
            case .success(let value): return FunctionInvocationResult(success: true, value: value, errorMessage: nil)
            case .failure(let message): return FunctionInvocationResult(success: false, value: nil, errorMessage: message)
            }
        } catch {
            return FunctionInvocationResult(success: false, value: nil, errorMessage: error.localizedDescription)
        }
    }

    private func invokeOptions() -> AgentInvokeOptions {
        var settings = makeExecutionSettings()
        settings.toolChoice = executionPreferences.toolChoiceMode == .auto ? nil : ToolChoice(mode: executionPreferences.toolChoiceMode, forcedToolName: nil)
        if executionPreferences.isJsonModeEnabled {
            settings.constrainedDecoding = .json()
        }
        return AgentInvokeOptions(
            executionSettings: settings,
            maxToolIterations: executionPreferences.maxToolIterations
        )
    }

    private func activePlugins() -> PluginRegistry {
        let filtered = PluginRegistry()
        kernel.plugins.allPlugins.filter { !disabledPlugins.contains($0.name) }.forEach { filtered.add($0) }
        return filtered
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
            let text = rendered.text.replacingOccurrences(of: #"\{\{\w+\}\}"#, with: userText, options: .regularExpression)
            rendered = RenderedTemplatePreview(text: text, hasUnresolvedPlaceholders: false)
        }
        return rendered.text
    }

    private func renderKernelTemplate(_ template: KernelPromptTemplate, variables: [String: String]) -> RenderedTemplatePreview {
        let text = template.render(variables)
        let hasUnresolved = text.range(of: #"\{\{\w+\}\}"#, options: .regularExpression) != nil
        return RenderedTemplatePreview(text: text, hasUnresolvedPlaceholders: hasUnresolved)
    }

    private let chatVariableKeys: Set<String> = ["text", "input", "message", "code"]

    private static func extractThinking(_ text: String) -> (visible: String, thinking: String?) {
        let bracketPattern = #"\[\[thinking\]\](.*?)\[\[/thinking\]\]"#
        if let regex = try? NSRegularExpression(pattern: bracketPattern, options: [.dotMatchesLineSeparators]),
           let match = regex.firstMatch(in: text, range: NSRange(text.startIndex..., in: text)) {
            let nsString = text as NSString
            let thinking = nsString.substring(with: match.range(at: 1))
                .trimmingCharacters(in: .whitespacesAndNewlines)
            let visible = regex.stringByReplacingMatches(
                in: text,
                options: [],
                range: NSRange(location: 0, length: nsString.length),
                withTemplate: ""
            ).trimmingCharacters(in: .whitespacesAndNewlines)
            return (visible, thinking.isEmpty ? nil : thinking)
        }
        let xmlPattern = #"<thinking>(.*?)</thinking>"#
        guard let regex = try? NSRegularExpression(pattern: xmlPattern, options: [.dotMatchesLineSeparators]) else {
            return (text, nil)
        }
        let nsString = text as NSString
        let results = regex.matches(in: text, options: [], range: NSRange(location: 0, length: nsString.length))
        guard let match = results.first else {
            return (text, nil)
        }
        let thinking = nsString.substring(with: match.range(at: 1)).trimmingCharacters(in: .whitespacesAndNewlines)
        let visible = regex.stringByReplacingMatches(
            in: text,
            options: [],
            range: NSRange(location: 0, length: nsString.length),
            withTemplate: ""
        ).trimmingCharacters(in: .whitespacesAndNewlines)
        return (visible, thinking.isEmpty ? nil : thinking)
    }

    private static func estimateTokens(_ text: String) -> Int {
        max(text.count / 4, 1)
    }

    func getSavedUserContext() -> String {
        SampleUserContextStore.load() ?? ""
    }

    func saveUserContext(_ note: String) {
        SampleUserContextStore.save(note)
    }

    func recallUserContext() {
        guard let saved = SampleUserContextStore.load() else { return }
        let block = "User context (recalled):\n\(saved)\n\n"
        let base = instructions.hasPrefix(block) ? String(instructions.dropFirst(block.count)) : instructions
        instructions = block + base
        startNewThread()
    }

    func memoryModuleSmokeGreet() -> String {
        MemoryConnectorFactory.memory(name: "sample").greet(lang: .en)
    }
}
