import CortexKernel
import CortexKernelCore
import Foundation

enum ToolCallMapper {
    static func map(_ records: [ToolCallRecord], totalMs: Int64) -> [ToolCallRecord] {
        guard !records.isEmpty else { return [] }
        let perCall = max(totalMs / Int64(records.count), 1)
        return records.map { record in
            let parts = parseName(record.call.name)
            return ToolCallRecord(
                id: record.call.id,
                pluginName: parts.plugin,
                functionName: parts.function,
                arguments: record.call.arguments,
                result: record.result,
                durationMs: perCall,
                success: !record.result.hasPrefix("Error:")
            )
        }
    }

    private static func parseName(_ name: String) -> (plugin: String, function: String) {
        if let dot = name.firstIndex(of: ".") {
            return (String(name[..<dot]), String(name[name.index(after: dot)...]))
        }
        return (name, name)
    }
}

enum ResponseParser {
    private static let thinkingPattern = #"\[\[thinking\]\](.*?)\[\[/thinking\]\]"#

    static func extractThinking(from text: String) -> (visible: String, thinking: String?) {
        guard let regex = try? NSRegularExpression(pattern: thinkingPattern, options: [.dotMatchesLineSeparators]) else {
            return (text, nil)
        }
        let range = NSRange(text.startIndex..., in: text)
        guard let match = regex.firstMatch(in: text, range: range),
              let thinkingRange = Range(match.range(at: 1), in: text) else {
            return (text, nil)
        }
        let thinking = String(text[thinkingRange]).trimmingCharacters(in: .whitespacesAndNewlines)
        let visible = regex.stringByReplacingMatches(in: text, range: range, withTemplate: "").trimmingCharacters(in: .whitespacesAndNewlines)
        return (visible, thinking.isEmpty ? nil : thinking)
    }

    static func estimateTokens(_ text: String) -> Int {
        max(text.count / 4, 1)
    }
}
