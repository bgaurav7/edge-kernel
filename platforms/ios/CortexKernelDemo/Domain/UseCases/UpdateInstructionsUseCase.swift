struct UpdateInstructionsUseCase: Sendable {
    private let repository: ChatRepository

    init(repository: ChatRepository) {
        self.repository = repository
    }

    func callAsFunction(_ text: String) {
        repository.updateInstructions(text)
    }
}
