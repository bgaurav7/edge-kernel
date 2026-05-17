import CortexKernel
import CortexKernelCore
import Foundation

enum ToolCallMapper {
    static func map(_ records: [ToolCallRecord], totalMs: Int64) -> [ToolCallRecord] {
        // In this architecture, ToolCallRecord is the source of truth from SDK.
        // UI mapping happens in the presentation layer via .toViewData() or similar.
        return records
    }

    static func extractThinking(_ text: String) -> (visible: String, thinking: String?) {
        let pattern = #"<thinking>(.*?)</thinking>"#
        guard let regex = try? NSRegularExpression(pattern: pattern, options: [.dotMatchesLineSeparators]) else {
            return (text, nil)
        }
        
        let nsString = text as NSString
        let results = regex.matches(in: text, options: [], range: NSRange(location: 0, length: nsString.length))
        
        guard let match = results.first else {
            return (text, nil)
        }
        
        let thinking = nsString.substring(with: match.range(at: 1)).trimmingCharacters(in: .whitespacesAndNewlines)
        let visible = regex.stringByReplacingMatches(in: text, options: [], range: NSRange(location: 0, length: nsString.length), withTemplate: "").trimmingCharacters(in: .whitespacesAndNewlines)
        return (visible, thinking.isEmpty ? nil : thinking)
    }

    static func estimateTokens(_ text: String) -> Int {
        max(text.count / 4, 1)
    }
}
