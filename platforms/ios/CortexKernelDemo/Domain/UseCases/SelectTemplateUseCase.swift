import Foundation

struct SelectTemplateUseCase {
    private let repository: ChatRepository

    init(repository: ChatRepository) {
        self.repository = repository
    }

    @discardableResult
    func callAsFunction(templateId: String?) -> PromptTemplateSummary? {
        repository.selectTemplate(templateId)
        return repository.getSelectedTemplate()
    }
}
