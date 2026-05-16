import Observation

@MainActor
@Observable
final class InfoViewModel {
    private let fetchModelInfo: FetchModelInfoUseCase
    private let repository: DefaultChatRepository

    init(
        fetchModelInfo: FetchModelInfoUseCase,
        repository: ChatRepository
    ) {
        self.fetchModelInfo = fetchModelInfo
        guard let defaultRepository = repository as? DefaultChatRepository else {
            fatalError("InfoViewModel requires DefaultChatRepository")
        }
        self.repository = defaultRepository
    }

    var connectorName: String { fetchModelInfo().connectorName }
    var modelId: String { fetchModelInfo().modelId }
    var turnCount: Int { fetchModelInfo().turnCount }
}
