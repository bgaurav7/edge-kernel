import Foundation
import EdgeKernelCoreKit
import Testing
@testable import EdgeKernel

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
        #expect(msg.metadata[MetadataKeys.toolCalls] != nil)
    }

    @Test("encoded tool calls stay valid JSON when arguments hold quotes")
    func toolCallArgumentsAreEscaped() throws {
        let h = ChatHistory()
        let nested = "{\"x\":\"a \\\\ b\"}"
        h.addAssistantWithToolCallsMessage([ToolCall(id: "tc1", name: "Foo.bar", arguments: ["o": nested])])
        let encoded = try #require(h.messages[0].metadata[MetadataKeys.toolCalls])
        let calls = try #require(JSONSerialization.jsonObject(with: Data(encoded.utf8)) as? [[String: Any]])
        #expect((calls[0]["arguments"] as? [String: String])?["o"] == nested)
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

    @Test("addUserImage stores base64 data and mime type")
    func addUserImage() {
        let history = ChatHistory()
        let data = Data([1, 2, 3])
        history.addUserImage(imageData: data, mimeType: "image/png")

        #expect(history.messages.count == 1)
        #expect(history.messages[0].role == .user)
        let part = history.messages[0].parts[0]
        #expect(part.type == .image)
        #expect(part.data == data.base64EncodedString())
        #expect(part.mimeType == "image/png")
    }

    @Test("addUserAudio stores base64 data and mime type")
    func addUserAudio() {
        let history = ChatHistory()
        let data = Data([1, 2, 3])
        history.addUserAudio(audioData: data)

        #expect(history.messages.count == 1)
        let part = history.messages[0].parts[0]
        #expect(part.type == .audio)
        #expect(part.data == data.base64EncodedString())
        #expect(part.mimeType == "audio/wav")
    }
}
