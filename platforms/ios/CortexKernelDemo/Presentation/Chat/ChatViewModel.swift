import CortexKernel
import CortexKernelCore

import Foundation
import Observation

@MainActor
@Observable
final class ChatViewModel {
    private let sendMessage: SendMessageUseCase
    private let clearChat: ClearChatUseCase
    private let cancelGeneration: CancelGenerationUseCase
    private let repository: ChatRepository

    init(
        sendMessage: SendMessageUseCase,
        clearChat: ClearChatUseCase,
        cancelGeneration: CancelGenerationUseCase,
        repository: ChatRepository
    ) {
        self.sendMessage = sendMessage
        self.clearChat = clearChat
        self.cancelGeneration = cancelGeneration
        self.repository = repository
    }

    var messages: [ChatMessageViewData] {
        repository.messages.map { $0.toViewData(showThinking: repository.executionPreferences.showThinking) }
    }

    var isLoading: Bool { repository.isLoading }
    var error: String? { repository.error }
    var canSend: Bool { !repository.isLoading }
    var isStreamingEnabled: Bool { repository.executionPreferences.isStreamingEnabled }
    var canStop: Bool {
        repository.isLoading &&
        (repository.messages.contains { $0.isStreaming } || repository.executionPreferences.isStreamingEnabled)
    }

    func onIntent(_ intent: ChatIntent) {
        switch intent {
        case .send(let text):
            Task { await sendMessage(text) }
        case .sendImage(let data, let mime, let prompt):
            Task { await repository.sendImage(data, mimeType: mime, prompt: prompt) }
        case .clear:
            clearChat()
        case .stopGeneration:
            cancelGeneration()
        case .dismissError:
            repository.dismissError()
        }
    }
}
