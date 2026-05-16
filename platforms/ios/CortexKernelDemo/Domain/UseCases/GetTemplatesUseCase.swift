import Foundation

struct GetTemplatesUseCase {
    private let repository: ChatRepository

    init(repository: ChatRepository) {
        self.repository = repository
    }

    func callAsFunction() -> [PromptTemplateSummary] {
        repository.getAvailableTemplates()
    }
}
