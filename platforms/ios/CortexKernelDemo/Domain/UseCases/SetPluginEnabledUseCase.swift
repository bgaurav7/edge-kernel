import Foundation

struct SetPluginEnabledUseCase {
    private let repository: ChatRepository

    init(repository: ChatRepository) {
        self.repository = repository
    }

    func callAsFunction(pluginName: String, enabled: Bool) {
        repository.setPluginEnabled(pluginName: pluginName, enabled: enabled)
    }
}
