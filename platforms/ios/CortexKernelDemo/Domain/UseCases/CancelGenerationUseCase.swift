import Foundation

struct CancelGenerationUseCase {
    private let repository: ChatRepository

    init(repository: ChatRepository) {
        self.repository = repository
    }

    func callAsFunction() {
        repository.stopGeneration()
    }
}
