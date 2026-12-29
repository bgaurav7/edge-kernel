import Foundation
import EdgeKernelCoreKit

public final class ToolCallChunkAssembler: @unchecked Sendable {
    private var partials: [Int32: PartialToolCall] = [:]

    private struct PartialToolCall {
        var id: String?
        var name: String?
        var arguments: String = ""
    }

    public init() {}

    public func processChunk(_ chunk: ToolCallChunk) -> [ToolCall] {
        var partial = partials[chunk.index] ?? PartialToolCall(id: nil, name: nil)
        if let id = chunk.id { partial.id = id }
        if let name = chunk.name { partial.name = name }
        partial.arguments += chunk.argumentsDelta
        partials[chunk.index] = partial
        return getAssembledCalls()
    }

    public func getAssembledCalls() -> [ToolCall] {
        partials.keys.sorted().compactMap { index in
            guard let p = partials[index] else { return nil }
            return ToolCall(id: p.id ?? "", name: p.name ?? "", arguments: [:])
        }
    }
    
    public func finalizeInference() -> [ToolCall] {
        partials.keys.sorted().compactMap { index in
            guard let p = partials[index] else { return nil }
            return ToolCall(id: p.id ?? "", name: p.name ?? "", arguments: parseArguments(p.arguments))
        }
    }

    private func parseArguments(_ json: String) -> [String: String] {
        guard let data = json.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: data, options: []) as? [String: Any]
        else { return [:] }
        var map: [String: String] = [:]
        for (k, v) in obj {
            map[k] = stringifyArgument(v)
        }
        return map
    }

    private func stringifyArgument(_ value: Any) -> String {
        if let s = value as? String { return s }
        if value is NSNull { return "null" }
        if let num = value as? NSNumber {
            // CFBoolean and CFNumber share NSNumber bridging: only the type ID tells them apart.
            if CFGetTypeID(num) == CFBooleanGetTypeID() {
                return num.boolValue ? "true" : "false"
            }
            return num.stringValue
        }
        if let dict = value as? [String: Any],
           let data = try? JSONSerialization.data(withJSONObject: dict, options: []),
           let text = String(data: data, encoding: .utf8) {
            return text
        }
        if let arr = value as? [Any],
           let data = try? JSONSerialization.data(withJSONObject: arr, options: []),
           let text = String(data: data, encoding: .utf8) {
            return text
        }
        return "\(value)"
    }
}
