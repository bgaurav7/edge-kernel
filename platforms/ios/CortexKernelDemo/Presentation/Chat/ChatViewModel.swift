import Foundation
import Observation

@MainActor
@Observable
final class ChatViewModel {
    private let sendMessage: SendMessageUseCase
    private let clearChat: ClearChatUseCase
    private let repository: DefaultChatRepository

    init(
        sendMessage: SendMessageUseCase,
        clearChat: ClearChatUseCase,
        repository: ChatRepository
    ) {
        self.sendMessage = sendMessage
        self.clearChat = clearChat
        guard let defaultRepository = repository as? DefaultChatRepository else {
            fatalError("ChatViewModel requires DefaultChatRepository")
        }
        self.repository = defaultRepository
    }

    var messages: [ChatMessageViewData] {
        repository.messages.map { $0.toViewData() }
    }

    var isLoading: Bool { repository.isLoading }
    var error: String? { repository.error }
    var canSend: Bool { !repository.isLoading }

    func onIntent(_ intent: ChatIntent) {
        switch intent {
        case .send(let text):
            Task { await sendMessage(text) }
        case .clear:
            clearChat()
        case .dismissError:
            repository.dismissError()
        }
    }
}
