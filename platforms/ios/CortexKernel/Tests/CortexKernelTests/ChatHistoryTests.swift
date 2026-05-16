import Testing
@testable import CortexKernel

@Suite("ChatHistory")
struct ChatHistoryTests {

    @Test("starts empty")
    func startsEmpty() {
        #expect(ChatHistory().messages.isEmpty)
    }

    @Test("appends messages in insertion order")
    func appendsInOrder() {
        let history = ChatHistory()
        history.addSystemMessage("sys")
        history.addUserMessage("hello")
        history.addAssistantMessage("hi")
        #expect(history.messages.count == 3)
        #expect(history.messages[0].role == .system)
        #expect(history.messages[1].role == .user)
        #expect(history.messages[2].role == .assistant)
    }

    @Test("message content is preserved")
    func contentPreserved() {
        let history = ChatHistory()
        history.addUserMessage("ping")
        #expect(history.messages[0].content == "ping")
    }
}
