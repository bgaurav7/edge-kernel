import Foundation
import Observation

@MainActor
@Observable
final class SettingsViewModel {
    private let updateInstructions: UpdateInstructionsUseCase
    private let sendMessage: SendMessageUseCase
    private let getTemplates: GetTemplatesUseCase
    private let selectTemplate: SelectTemplateUseCase
    private let updateTemplateVariables: UpdateTemplateVariablesUseCase
    private let repository: ChatRepository

    var instructions: String = ""
    var showAppliedConfirmation = false
    var showTemplateAppliedConfirmation = false
    var templateError: String?

    var templates: [PromptTemplateSummary] { getTemplates() }
    var selectedTemplate: PromptTemplateSummary? { repository.selectedTemplate }
    var activeTemplate: PromptTemplateSummary? { repository.activeTemplate }
    var templateVariables: [String: String] { repository.templateVariables }

    var isStreamingEnabled: Bool { repository.isStreamingEnabled }

    var renderedPreview: String {
        repository.renderSelectedTemplatePreview().text
    }

    var previewHasUnresolvedPlaceholders: Bool {
        repository.renderSelectedTemplatePreview().hasUnresolvedPlaceholders
    }

    init(
        updateInstructions: UpdateInstructionsUseCase,
        sendMessage: SendMessageUseCase,
        getTemplates: GetTemplatesUseCase,
        selectTemplate: SelectTemplateUseCase,
        updateTemplateVariables: UpdateTemplateVariablesUseCase,
        repository: ChatRepository
    ) {
        self.updateInstructions = updateInstructions
        self.sendMessage = sendMessage
        self.getTemplates = getTemplates
        self.selectTemplate = selectTemplate
        self.updateTemplateVariables = updateTemplateVariables
        self.repository = repository
        instructions = repository.instructions
    }

    func apply(_ text: String) {
        updateInstructions(text)
        instructions = repository.instructions
        showAppliedConfirmation = true
    }

    func loadInstructions() {
        instructions = repository.instructions
    }

    func onSelectTemplate(_ template: PromptTemplateSummary?) {
        templateError = nil
        selectTemplate(templateId: template?.templateId)
    }

    func setVariable(_ key: String, value: String) {
        templateError = nil
        _ = updateTemplateVariables([key: value])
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
        await sendMessage(preview)
        showTemplateAppliedConfirmation = true
    }

    func dismissTemplateApplied() {
        showTemplateAppliedConfirmation = false
    }

    func setStreamingEnabled(_ enabled: Bool) {
        repository.setStreamingEnabled(enabled)
    }
}
