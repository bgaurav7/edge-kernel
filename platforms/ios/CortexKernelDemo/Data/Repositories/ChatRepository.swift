import Foundation

@MainActor
protocol ChatRepository: AnyObject {
    var messages: [ConversationMessage] { get }
    var isLoading: Bool { get }
    var error: String? { get }
    var instructions: String { get }

    func sendMessage(_ text: String) async
    func clear()
    func updateInstructions(_ text: String)
    func getModelInfo() -> ModelInfo
    func dismissError()
}
