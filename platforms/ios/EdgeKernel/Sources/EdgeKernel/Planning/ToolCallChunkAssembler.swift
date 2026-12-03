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
        guard !json.trimmingCharacters(in: .whitespaces).isEmpty else { return [:] }
        var map: [String: String] = [:]
        let content = json.trimmingCharacters(in: .whitespaces).trimmingCharacters(in: CharacterSet(charactersIn: "{}"))
        content.split(separator: ",").forEach { pair in
            let parts = pair.split(separator: ":", maxSplits: 1)
            if parts.count == 2 {
                let k = parts[0].trimmingCharacters(in: .whitespaces).trimmingCharacters(in: CharacterSet(charactersIn: "\""))
                let v = parts[1].trimmingCharacters(in: .whitespaces).trimmingCharacters(in: CharacterSet(charactersIn: "\""))
                if !k.isEmpty { map[k] = v }
            }
        }
        return map
    }
}
