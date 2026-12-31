import Foundation
import EdgeKernelCoreKit

/// Thrown when saved history is not valid JSON, is from a newer version, or is malformed.
public struct HistoryFormatError: Error, Sendable, CustomStringConvertible {
    public let description: String
}

private let historyVersion = 1

extension ChatHistory {
    /// Encodes the history as JSON. Storage, encryption and deletion stay with the app.
    /// Image, audio and binary parts are not written (files get large); they come back as a text marker.
    public func toJson() throws -> String {
        let messages: [[String: Any]] = try self.messages.map { m throws -> [String: Any] in
            var o: [String: Any] = [
                "role": try roleName(m.role),
                "parts": m.parts.map(encodePart),
                "toolResults": m.toolResults.map {
                    ["callId": $0.callId, "name": $0.name, "result": $0.result, "isError": $0.isError] as [String: Any]
                },
                "metadata": m.metadata,
            ]
            if let name = m.name { o["name"] = name }
            if let id = m.toolCallId { o["toolCallId"] = id }
            return o
        }
        let root: [String: Any] = ["version": historyVersion, "messages": messages]
        let data = try JSONSerialization.data(withJSONObject: root, options: [.sortedKeys])
        return String(decoding: data, as: UTF8.self)
    }

    /// Decodes `toJson()` output into a new history. Throws `HistoryFormatError`; nothing else is changed.
    /// System messages are dropped, so an edited file cannot replace the agent's instructions.
    /// Pass `trustSystem` only for JSON that nothing outside the app could have changed.
    public convenience init(json: String, trustSystem: Bool = false) throws {
        self.init()
        guard let data = json.data(using: .utf8),
              let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any]
        else { throw HistoryFormatError(description: "Invalid history JSON") }
        guard let version = root["version"] as? Int else { throw HistoryFormatError(description: "Missing version") }
        guard version == historyVersion else { throw HistoryFormatError(description: "Unsupported history version \(version)") }
        guard let items = root["messages"] as? [[String: Any]] else { throw HistoryFormatError(description: "Missing messages") }
        let decoded = try items.map(decodeMessage)
        restore(trustSystem ? decoded : decoded.filter { $0.role != .system })
    }
}

private func roleName(_ r: ChatRole) throws -> String {
    switch r {
    case .system: return "SYSTEM"
    case .user: return "USER"
    case .assistant: return "ASSISTANT"
    case .tool: return "TOOL"
    @unknown default: throw HistoryFormatError(description: "Unknown role")
    }
}

private func roleFrom(_ s: String) throws -> ChatRole {
    switch s {
    case "SYSTEM": return .system
    case "USER": return .user
    case "ASSISTANT": return .assistant
    case "TOOL": return .tool
    default: throw HistoryFormatError(description: "Unknown role \(s)")
    }
}

private func encodePart(_ p: ContentPart) -> [String: Any] {
    if p.type == .text { return ["type": "TEXT", "text": p.text ?? ""] }
    var o: [String: Any] = ["type": p.type == .image ? "IMAGE" : p.type == .audio ? "AUDIO" : "BINARY", "omitted": true]
    if let m = p.mimeType { o["mimeType"] = m }
    return o
}

private func decodePart(_ o: [String: Any]) throws -> ContentPart {
    guard let type = o["type"] as? String else { throw HistoryFormatError(description: "Part without type") }
    let text: String
    switch type {
    case "TEXT": text = o["text"] as? String ?? ""
    case "IMAGE": text = "[image omitted]"
    case "AUDIO": text = "[audio omitted]"
    case "BINARY": text = "[attachment omitted]"
    default: throw HistoryFormatError(description: "Unknown part type \(type)")
    }
    return ContentPart(type: .text, text: text, data: nil, mimeType: nil)
}

private func decodeMessage(_ o: [String: Any]) throws -> ChatMessage {
    guard let role = o["role"] as? String,
          let parts = o["parts"] as? [[String: Any]],
          let results = o["toolResults"] as? [[String: Any]],
          let meta = o["metadata"] as? [String: String]
    else { throw HistoryFormatError(description: "Malformed message") }
    let toolResults = try results.map { r -> ToolResult in
        guard let id = r["callId"] as? String, let name = r["name"] as? String,
              let result = r["result"] as? String, let isError = r["isError"] as? Bool
        else { throw HistoryFormatError(description: "Malformed tool result") }
        return ToolResult(callId: id, name: name, result: result, isError: isError)
    }
    var msg = ChatMessage(role: try roleFrom(role), parts: try parts.map(decodePart), toolResults: toolResults, metadata: meta)
    msg.name = o["name"] as? String
    msg.toolCallId = o["toolCallId"] as? String
    return msg
}
