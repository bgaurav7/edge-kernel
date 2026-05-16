import CortexKernel
import Observation

@MainActor
@Observable
final class SettingsViewModel {
    private let updateInstructions: UpdateInstructionsUseCase
    private let sendMessage: SendMessageUseCase
    private let repository: ChatRepository

    var instructions: String = ""
    var showAppliedConfirmation = false

    // Template state
    let templates: [KernelPromptTemplate] = BuiltInTemplates.all
    var selectedTemplate: KernelPromptTemplate? = nil
    var templateVariables: [String: String] = [:]
    var showTemplateSentConfirmation = false

    var renderedPreview: String {
        guard let template = selectedTemplate else { return "" }
        return template.render(templateVariables)
    }

    init(
        updateInstructions: UpdateInstructionsUseCase,
        sendMessage: SendMessageUseCase,
        repository: ChatRepository
    ) {
        self.updateInstructions = updateInstructions
        self.sendMessage = sendMessage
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

    func selectTemplate(_ template: KernelPromptTemplate?) {
        selectedTemplate = template
        templateVariables = template?.variables.reduce(into: [:]) { $0[$1] = "" } ?? [:]
        showTemplateSentConfirmation = false
    }

    func setVariable(_ key: String, value: String) {
        templateVariables[key] = value
    }

    func sendTemplatePrompt() async {
        guard let template = selectedTemplate else { return }
        let rendered = renderedPreview
        guard !rendered.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return }
        await sendMessage(rendered)
        showTemplateSentConfirmation = true
    }

    func dismissTemplateSent() {
        showTemplateSentConfirmation = false
    }
}
