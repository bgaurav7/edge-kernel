import Foundation

struct UpdateTemplateVariablesUseCase {
    private let repository: ChatRepository

    init(repository: ChatRepository) {
        self.repository = repository
    }

    func callAsFunction(_ values: [String: String]) -> RenderedTemplatePreview {
        repository.updateTemplateVariables(values)
    }
}
