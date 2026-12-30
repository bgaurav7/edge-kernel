import Foundation
import EdgeKernelCoreKit

public final class ChatHistory: @unchecked Sendable {
    private var _messages: [ChatMessage] = []
    public var messages: [ChatMessage] { _messages }

    public init() {}

    public func addSystemMessage(_ content: String) { append(role: .system, text: content) }
    public func addUserMessage(_ content: String) { append(role: .user, text: content) }
    public func addAssistantMessage(_ content: String) { append(role: .assistant, text: content) }

    public func addUserImage(imageData: Data, mimeType: String) {
        let base64 = imageData.base64EncodedString()
        let part = ContentPart(type: .image, text: nil, data: base64, mimeType: mimeType)
        _messages.append(ChatMessage(role: .user, parts: [part], toolResults: [], metadata: [:]))
    }

    public func addUserAudio(audioData: Data) {
        let base64 = audioData.base64EncodedString()
        let part = ContentPart(type: .audio, text: nil, data: base64, mimeType: "audio/wav")
        _messages.append(ChatMessage(role: .user, parts: [part], toolResults: [], metadata: [:]))
    }

    public func addAssistantWithToolCallsMessage(_ toolCalls: [ToolCall], content: String? = nil) {
        let meta = [MetadataKeys.toolCalls: encodeToolCalls(toolCalls)]
        let parts: [ContentPart]
        if let content = content, !content.isEmpty {
            parts = [ContentPart(type: .text, text: content, data: nil, mimeType: nil)]
        } else {
            parts = []
        }
        _messages.append(ChatMessage(role: .assistant, parts: parts, toolResults: [], metadata: meta))
    }

    public func addToolResultMessage(toolCallId: String, toolName: String, result: String, isError: Bool = false) {
        let toolResult = ToolResult(callId: toolCallId, name: toolName, result: result, isError: isError)
        var msg = ChatMessage(role: .tool, parts: [], toolResults: [toolResult], metadata: [:])
        msg.toolCallId = toolCallId
        _messages.append(msg)
    }

    public func clear() { _messages = [] }

    /// Puts `content` first unless a system message is already there.
    func ensureSystemMessage(_ content: String) {
        guard !content.isEmpty, !_messages.contains(where: { $0.role == .system }) else { return }
        addSystemMessage(content)
        _messages.insert(_messages.removeLast(), at: 0)
    }

    func restore(_ messages: [ChatMessage]) { _messages = messages }

    private func append(role: ChatRole, text: String) {
        guard !text.isEmpty else { return }
        let part = ContentPart(type: .text, text: text, data: nil, mimeType: nil)
        _messages.append(ChatMessage(role: role, parts: [part], toolResults: [], metadata: [:]))
    }

    private func encodeToolCalls(_ calls: [ToolCall]) -> String {
        let items: [[String: Any]] = calls.map { ["id": $0.id, "name": $0.name, "arguments": $0.arguments] }
        guard let data = try? JSONSerialization.data(withJSONObject: items),
              let text = String(data: data, encoding: .utf8) else { return "[]" }
        return text
    }
}
