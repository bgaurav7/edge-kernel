struct SendMessageUseCase: Sendable {
    private let repository: ChatRepository

    init(repository: ChatRepository) {
        self.repository = repository
    }

    func callAsFunction(_ text: String) async {
        await repository.sendMessage(text)
    }
}
