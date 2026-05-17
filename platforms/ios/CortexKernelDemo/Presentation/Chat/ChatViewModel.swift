import CortexKernel
import CortexKernelCore
import Foundation
import Observation

@MainActor
@Observable
final class ChatViewModel {
    private let repository: ChatRepository

    init(repository: ChatRepository) {
        self.repository = repository
    }

    var messages: [ChatMessageUi] {
        repository.messages.map {
            $0.toUiModel(showThinking: repository.executionPreferences.showThinking)
        }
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
            Task { await repository.sendMessage(text) }
        case .sendImage(let data, let mime, let prompt):
            Task { await repository.sendImage(data, mimeType: mime, prompt: prompt) }
        case .sendAudio(let data, let mime, let prompt):
            Task {
                await repository.sendAudio(
                    data,
                    mimeType: mime,
                    prompt: prompt.isEmpty ? "Describe this audio." : prompt
                )
            }
        case .clear:
            repository.clear()
        case .stopGeneration:
            repository.stopGeneration()
        case .dismissError:
            repository.dismissError()
        }
    }
}
