@preconcurrency import CortexKernelCore
import Foundation


/// Ordered list of `ChatMessage`s representing the full conversation context.
///
/// Internally stores `CortexKernelCore.ChatMessage` objects so that the conversation
/// history can be forwarded directly to any `ChatCompletionConnector` without mapping.
public final class ChatHistory: @unchecked Sendable {

    private var _messages: [ChatMessage] = []

    public var messages: [ChatMessage] { _messages }

    public init() {}

    // MARK: - Append helpers

    public func addSystemMessage(_ content: String) {
        append(role: .system, text: content)
    }

    public func addUserMessage(_ content: String) {
        append(role: .user, text: content)
    }

    public func addAssistantMessage(_ content: String) {
        append(role: .assistant, text: content)
    }

    /// Adds a user message with an image from raw data.
    public func addUserImage(
        imageData: Data,
        mimeType: String,
        detail: ImageDetail = .auto
    ) {
        let part = ContentPart(
            type: .image,
            imageBytes: imageData.map { Int8(bitPattern: $0) },
            imageMimeType: mimeType,
            imageDetail: detail,
            metadata: [:]
        )
        _messages.append(ChatMessage(role: .user, parts: [part], toolResults: [], metadata: [:]))
    }

    /// Adds a user message with an image from a URL or file path.
    public func addUserImage(imageUrl: String) {
        let part = ContentPart(
            type: .image,
            imageUrl: imageUrl,
            metadata: [:]
        )
        _messages.append(ChatMessage(role: .user, parts: [part], toolResults: [], metadata: [:]))
    }

    /// Adds a user message with audio from raw data (WAV).
    public func addUserAudio(audioData: Data) {
        let part = ContentPart(
            type: .audio,
            audioBytes: audioData.map { Int8(bitPattern: $0) },
            metadata: [:]
        )
        _messages.append(ChatMessage(role: .user, parts: [part], toolResults: [], metadata: [:]))
    }

    /// Adds a user message with audio from a URL or file path (WAV).
    public func addUserAudio(audioUrl: String) {
        let part = ContentPart(
            type: .audio,
            audioUrl: audioUrl,
            metadata: [:]
        )
        _messages.append(ChatMessage(role: .user, parts: [part], toolResults: [], metadata: [:]))
    }

    /// Appends a message with multiple content parts.
    public func addMessage(role: ChatRole, parts: [ContentPart]) {
        _messages.append(ChatMessage(role: role, parts: parts, toolResults: [], metadata: [:]))
    }

    /// Appends an assistant turn that only requested tool calls (no reply text).
    ///
    /// The tool-call list is JSON-encoded into `metadata[metaToolCallsKey]` because
    /// `CortexKernelCore.ChatMessage` does not have a direct `toolCalls` field for the
    /// assistant role — that field belongs to `ToolResult` inside the subsequent TOOL turn.
    public func addAssistantWithToolCallsMessage(_ toolCalls: [ToolCall]) {
        let meta = [ChatHistory.metaToolCallsKey: encodeToolCalls(toolCalls)]
        let msg = ChatMessage(
            role: .assistant,
            parts: [.text("")],
            toolResults: [],
            metadata: meta
        )
        _messages.append(msg)
    }

    /// Appends a TOOL-role message carrying the result of one function invocation.
    public func addToolResultMessage(toolCallId: String, toolName: String = "", result: String, isError: Bool = false) {
        let toolResult = ToolResult(callId: toolCallId, name: toolName, result: result, isError: isError)
        let msg = ChatMessage(
            role: .tool,
            parts: [.text("")],
            toolResults: [toolResult],
            toolCallId: toolCallId,
            metadata: [:]
        )
        _messages.append(msg)
    }

    /// Removes all messages. Safe to call on an already-empty history.
    public func clear() {
        _messages.removeAll()
    }

    // MARK: - Private helpers

    private func append(role: ChatRole, text: String) {
        _messages.append(
            ChatMessage(role: role, parts: [.text(text)], toolResults: [], metadata: [:])
        )
    }

    private func encodeToolCalls(_ toolCalls: [ToolCall]) -> String {
        let items = toolCalls.map { tc in
            """
            {"id":"\(esc(tc.id))","name":"\(esc(tc.name))","arguments":{\(tc.arguments.map { k, v in "\"\(esc(k))\":\"\(esc(v))\"" }.joined(separator: ","))}}
            """
        }
        return "[\(items.joined(separator: ","))]"
    }

    private func esc(_ s: String) -> String {
        s.replacingOccurrences(of: "\\", with: "\\\\")
            .replacingOccurrences(of: "\"", with: "\\\"")
    }

    static let metaToolCallsKey = "__tool_calls"
}
