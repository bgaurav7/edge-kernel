import Foundation
import Observation
import CortexKernel
import CortexKernelCore

@MainActor
@Observable
final class SettingsViewModel {
    private let repository: ChatRepository

    var instructions: String = ""
    var showAppliedConfirmation = false
    var showTemplateAppliedConfirmation = false
    var templateError: String?
    var memoryStatusMessage: String?
    var savedUserContext: String { repository.getSavedUserContext() }

    var templates: [PromptTemplateSummary] { repository.getAvailableTemplates() }
    var selectedTemplate: PromptTemplateSummary? { repository.selectedTemplate }
    var activeTemplate: PromptTemplateSummary? { repository.activeTemplate }
    var templateVariables: [String: String] { repository.templateVariables }

    var isStreamingEnabled: Bool { repository.executionPreferences.isStreamingEnabled }
    var maxToolIterations: Int { repository.executionPreferences.maxToolIterations }
    var toolChoiceMode: ToolChoiceMode { repository.executionPreferences.toolChoiceMode }
    var isJsonModeEnabled: Bool { repository.executionPreferences.isJsonModeEnabled }
    var showThinking: Bool { repository.executionPreferences.showThinking }
    var showDiagnostics: Bool { repository.executionPreferences.showDiagnostics }
    var modelInfo: CortexKernelCore.ModelInfo { repository.getModelInfo() }
    var plugins: [PluginSummary] { repository.getPlugins() }

    var renderedPreview: String {
        repository.renderSelectedTemplatePreview().text
    }

    var previewHasUnresolvedPlaceholders: Bool {
        repository.renderSelectedTemplatePreview().hasUnresolvedPlaceholders
    }

    init(repository: ChatRepository) {
        self.repository = repository
        instructions = repository.instructions
    }

    func apply(_ text: String) {
        repository.updateInstructions(text)
        instructions = repository.instructions
        showAppliedConfirmation = true
    }

    func loadInstructions() {
        instructions = repository.instructions
    }

    func onSelectTemplate(_ template: PromptTemplateSummary?) {
        templateError = nil
        repository.selectTemplate(template?.templateId)
    }

    func setVariable(_ key: String, value: String) {
        templateError = nil
        _ = repository.updateTemplateVariables([key: value])
    }

    func applyTemplate() {
        templateError = nil
        do {
            _ = try repository.applyActiveTemplate()
            showTemplateAppliedConfirmation = true
        } catch {
            templateError = error.localizedDescription
        }
    }

    func sendTemplatePrompt() async {
        templateError = nil
        let preview = renderedPreview
        guard !preview.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            templateError = "Rendered prompt is empty"
            return
        }
        if previewHasUnresolvedPlaceholders {
            templateError = "Fill all template variables before sending"
            return
        }
        await repository.sendMessage(preview)
        showTemplateAppliedConfirmation = true
    }

    func dismissTemplateApplied() {
        showTemplateAppliedConfirmation = false
    }

    func setStreamingEnabled(_ enabled: Bool) {
        repository.setStreamingEnabled(enabled)
    }

    func setMaxToolIterations(_ value: Int) {
        repository.setMaxToolIterations(value)
    }

    func setToolChoiceMode(_ mode: ToolChoiceMode) {
        repository.setToolChoiceMode(mode)
    }

    func setJsonModeEnabled(_ enabled: Bool) {
        repository.setJsonModeEnabled(enabled)
    }

    func setShowThinking(_ enabled: Bool) {
        repository.setShowThinking(enabled)
    }

    func setShowDiagnostics(_ enabled: Bool) {
        repository.setShowDiagnostics(enabled)
    }

    func setPluginEnabled(_ pluginName: String, enabled: Bool) {
        repository.setPluginEnabled(pluginName: pluginName, enabled: enabled)
    }

    func saveUserContext(_ note: String) {
        repository.saveUserContext(note)
        memoryStatusMessage = "Saved. Memory module: \(repository.memoryModuleSmokeGreet())"
    }

    func recallUserContext() {
        repository.recallUserContext()
        instructions = repository.instructions
        memoryStatusMessage = "Recalled into system instructions."
    }
}
