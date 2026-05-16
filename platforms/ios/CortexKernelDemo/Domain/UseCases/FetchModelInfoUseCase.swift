struct FetchModelInfoUseCase: Sendable {
    private let repository: ChatRepository

    init(repository: ChatRepository) {
        self.repository = repository
    }

    func callAsFunction() -> ModelInfo {
        repository.getModelInfo()
    }
}
