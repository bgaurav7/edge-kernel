import Foundation
import EdgeKernelCoreKit
import Testing
@testable import EdgeKernel

@Suite("ChatHistory JSON")
struct HistoryJsonTests {

    private func full() -> ChatHistory {
        let h = ChatHistory()
        h.addSystemMessage("be brief \"quoted\"\nline")
        h.addUserMessage("weather in Paris?")
        h.addAssistantWithToolCallsMessage(
            [ToolCall(id: "c1", name: "weather", arguments: ["city": "Paris"])], content: "checking")
        h.addToolResultMessage(toolCallId: "c1", toolName: "weather", result: "sunny, 21°C", isError: false)
        h.addToolResultMessage(toolCallId: "c2", toolName: "weather", result: "boom", isError: true)
        h.addAssistantMessage("It is sunny. ☀")
        return h
    }

    private func shape(_ h: ChatHistory) -> [String] {
        h.messages.map { m in
            let parts = m.parts.map { "\($0.type)|\($0.text ?? "-")|\($0.mimeType ?? "-")" }.joined(separator: ";")
            let results = m.toolResults.map { "\($0.callId)|\($0.name)|\($0.result)|\($0.isError)" }.joined(separator: ";")
            let meta = m.metadata.sorted { $0.key < $1.key }.map { "\($0.key)=\($0.value)" }.joined(separator: ",")
            return "\(m.role)/\(m.name ?? "-")/\(m.toolCallId ?? "-")/\(meta)/\(parts)/\(results)"
        }
    }

    @Test("round trip keeps system, user, assistant, tool call and tool result messages")
    func roundTrip() throws {
        let original = full()
        let restored = try ChatHistory(json: original.toJson(), trustSystem: true)
        #expect(shape(restored) == shape(original))
    }

    @Test("a restored file cannot bring its own system message unless trusted")
    func systemDropped() throws {
        let restored = try ChatHistory(json: full().toJson())
        #expect(!restored.messages.contains { $0.role == .system })
    }

    @Test("empty history round trips")
    func empty() throws {
        #expect(try ChatHistory(json: ChatHistory().toJson()).messages.isEmpty)
    }

    @Test("broken json and a newer version fail")
    func badInput() {
        for bad in ["", "not json", "{", #"{"version":2,"messages":[]}"#, #"{"messages":[]}"#,
                    #"{"version":1}"#, #"{"version":1,"messages":[{"role":"NOPE","parts":[]}]}"#] {
            #expect(throws: HistoryFormatError.self, "accepted: \(bad)") { try ChatHistory(json: bad) }
        }
    }

    @Test("images and audio are left out and marked")
    func mediaLeftOut() throws {
        let h = ChatHistory()
        h.addUserMessage("look")
        h.addUserImage(imageData: Data([1, 2, 3]), mimeType: "image/png")
        h.addUserAudio(audioData: Data([4, 5]))
        let json = try h.toJson()
        #expect(!json.contains("AQID"))
        let r = try ChatHistory(json: json).messages
        #expect(r.count == 3)
        #expect(r[1].parts.count == 1 && r[1].parts[0].type == .text && r[1].parts[0].text == "[image omitted]")
        #expect(r[2].parts[0].text == "[audio omitted]")
    }
}
