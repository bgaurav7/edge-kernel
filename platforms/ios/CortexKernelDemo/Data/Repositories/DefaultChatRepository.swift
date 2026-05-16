import CortexKernel
import Foundation
import Observation

@MainActor
@Observable
final class DefaultChatRepository: ChatRepository {
    static let defaultInstructions = "You are a helpful assistant."

    private(set) var messages: [ConversationMessage] = []
    private(set) var isLoading = false
    private(set) var error: String?
    private(set) var instructions: String = defaultInstructions

    private let kernel: CortexKernel
    private let connector: StubConnector
    private var agent: ChatCompletionAgent
    private var lastModelId: String? = StubConnector.modelId

    init(kernel: CortexKernel, connector: StubConnector) {
        self.kernel = kernel
        self.connector = connector
        self.agent = ChatCompletionAgent(kernel: kernel, instructions: Self.defaultInstructions)
    }

    func sendMessage(_ text: String) async {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, !isLoading else { return }

        isLoading = true
        error = nil
        messages.append(ConversationMessage(role: .user, text: trimmed))

        do {
            try await Task.sleep(nanoseconds: 700_000_000)
            let response = try agent.invoke(trimmed)
            lastModelId = response.modelId
            messages.append(ConversationMessage(role: .assistant, text: response.text))
        } catch {
            let message = error.localizedDescription
            messages.append(ConversationMessage(role: .assistant, text: "Error: \(message)", isError: true))
            self.error = message
        }

        isLoading = false
    }

    func clear() {
        agent = ChatCompletionAgent(kernel: kernel, instructions: instructions)
        messages = []
        error = nil
    }

    func updateInstructions(_ text: String) {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        instructions = trimmed.isEmpty ? Self.defaultInstructions : trimmed
        clear()
    }

    func getModelInfo() -> ModelInfo {
        ModelInfo(
            connectorName: StubConnector.connectorName,
            modelId: lastModelId ?? StubConnector.modelId,
            turnCount: messages.filter { $0.role == .assistant && !$0.isError }.count
        )
    }

    func dismissError() {
        error = nil
    }
}
