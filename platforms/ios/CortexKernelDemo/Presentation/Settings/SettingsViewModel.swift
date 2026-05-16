import Observation

@MainActor
@Observable
final class SettingsViewModel {
    private let updateInstructions: UpdateInstructionsUseCase
    private let repository: ChatRepository

    var instructions: String = ""
    var showAppliedConfirmation = false

    init(
        updateInstructions: UpdateInstructionsUseCase,
        repository: ChatRepository
    ) {
        self.updateInstructions = updateInstructions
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
}
