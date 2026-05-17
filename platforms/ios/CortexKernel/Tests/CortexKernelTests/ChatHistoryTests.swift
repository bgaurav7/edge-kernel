import Foundation
import CortexKernelCore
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

    @Test("message textContent is preserved")
    func contentPreserved() {
        let history = ChatHistory()
        history.addUserMessage("ping")
        #expect(history.messages[0].textContent == "ping")
    }

    @Test("addSystemMessage stores system role")
    func systemRole() {
        let h = ChatHistory()
        h.addSystemMessage("You are an AI.")
        #expect(h.messages[0].role == .system)
        #expect(h.messages[0].textContent == "You are an AI.")
    }

    @Test("addAssistantWithToolCallsMessage stores assistant role with metadata")
    func assistantToolCallsMetadata() {
        let h = ChatHistory()
        let tc = ToolCall(id: "tc1", name: "Foo.bar", arguments: ["x": "1"])
        h.addAssistantWithToolCallsMessage([tc])
        let msg = h.messages[0]
        #expect(msg.role == .assistant)
        #expect(msg.metadata["__tool_calls"] != nil)
    }

    @Test("addToolResultMessage stores tool role with ToolResult")
    func toolResultMessage() {
        let h = ChatHistory()
        h.addToolResultMessage(toolCallId: "tc1", toolName: "Foo.bar", result: "42")
        let msg = h.messages[0]
        #expect(msg.role == .tool)
        #expect(msg.toolCallId == "tc1")
        #expect(msg.toolResults.first?.result == "42")
        #expect(msg.toolResults.first?.name == "Foo.bar")
        #expect(msg.toolResults.first?.isError == false)
    }

    @Test("addToolResultMessage isError flag propagated")
    func toolResultError() {
        let h = ChatHistory()
        h.addToolResultMessage(toolCallId: "tc2", toolName: "Fail.fn", result: "Error: oops", isError: true)
        #expect(h.messages[0].toolResults.first?.isError == true)
    }

    @Test("clear removes all messages")
    func clearRemovesAll() {
        let h = ChatHistory()
        h.addUserMessage("a")
        h.addUserMessage("b")
        h.clear()
        #expect(h.messages.isEmpty)
    }

    @Test("clear on empty history is safe")
    func clearEmpty() {
        let h = ChatHistory()
        h.clear()
        #expect(h.messages.isEmpty)
    }

    @Test("addUserImage stores image data and detail")
    func addUserImage() {
        let history = ChatHistory()
        let data = Data([1, 2, 3])
        history.addUserImage(imageData: data, mimeType: "image/png", detail: .high)

        #expect(history.messages.count == 1)
        #expect(history.messages[0].role == .user)
        let part = history.messages[0].parts[0]
        #expect(part.type == .image)
        #expect(part.imageBytes == data.map { Int8(bitPattern: $0) })
        #expect(part.imageMimeType == "image/png")
        #expect(part.imageDetail == .high)
    }

    @Test("addUserAudio stores audio bytes")
    func addUserAudio() {
        let history = ChatHistory()
        let data = Data([1, 2, 3])
        history.addUserAudio(audioData: data)

        #expect(history.messages.count == 1)
        let part = history.messages[0].parts[0]
        #expect(part.type == .audio)
        #expect(part.audioBytes == data.map { Int8(bitPattern: $0) })
    }
}
