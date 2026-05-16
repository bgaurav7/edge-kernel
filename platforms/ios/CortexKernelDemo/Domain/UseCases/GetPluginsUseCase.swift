import Foundation

struct GetPluginsUseCase {
    private let repository: ChatRepository

    init(repository: ChatRepository) {
        self.repository = repository
    }

    func callAsFunction() -> [PluginSummary] {
        repository.getPlugins()
    }
}
