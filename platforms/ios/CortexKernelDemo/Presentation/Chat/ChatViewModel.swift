import Foundation
import Observation

@MainActor
@Observable
final class ChatViewModel {
    private let sendMessage: SendMessageUseCase
    private let clearChat: ClearChatUseCase
    private let repository: ChatRepository

    init(
        sendMessage: SendMessageUseCase,
        clearChat: ClearChatUseCase,
        repository: ChatRepository
    ) {
        self.sendMessage = sendMessage
        self.clearChat = clearChat
        self.repository = repository
    }

    var messages: [ChatMessageViewData] {
        repository.messages.map { $0.toViewData() }
    }

    var isLoading: Bool { repository.isLoading }
    var error: String? { repository.error }
    var canSend: Bool { !repository.isLoading }
    var isStreamingEnabled: Bool { repository.isStreamingEnabled }
    var canStop: Bool {
        repository.isLoading && repository.isStreamingEnabled &&
        repository.messages.contains { $0.isStreaming }
    }

    func onIntent(_ intent: ChatIntent) {
        switch intent {
        case .send(let text):
            Task { await sendMessage(text) }
        case .clear:
            clearChat()
        case .stopGeneration:
            repository.stopGeneration()
        case .dismissError:
            repository.dismissError()
        }
    }
}
