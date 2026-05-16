import Foundation

/// Lightweight prompt template supporting `{{variable}}` interpolation.
///
/// Variables are supplied as a plain `[String: Any]` dictionary at render time.
/// Missing keys are left as-is (`{{key}}`), so callers can chain partial renders
/// or detect unfilled variables.
///
/// ```swift
/// let tmpl = KernelPromptTemplate(name: "Translate", template: "Translate {{input}} to {{language}}.")
/// let prompt = tmpl.render(["input": "Hello", "language": "French"])
/// // → "Translate Hello to French."
/// ```
public struct KernelPromptTemplate: Sendable {
    /// Human-readable label shown in template pickers.
    public let name: String
    /// Raw template string containing `{{variable}}` placeholders.
    public let template: String

    public init(name: String = "Template", template: String) {
        self.name = name
        self.template = template
    }

    /// Distinct variable names declared in `template`, in order of first appearance.
    public var variables: [String] {
        var seen = Set<String>()
        var result: [String] = []
        var search = template[...]
        while let open = search.range(of: "{{"),
              let close = search[open.upperBound...].range(of: "}}") {
            let key = String(search[open.upperBound..<close.lowerBound])
            if key.allSatisfy({ $0.isLetter || $0.isNumber || $0 == "_" }) && !key.isEmpty {
                if seen.insert(key).inserted { result.append(key) }
            }
            search = search[close.upperBound...]
        }
        return result
    }

    /// Substitutes all `{{key}}` placeholders with values from `variables`.
    /// Missing keys are left as-is so callers can chain partial renders.
    public func render(_ variables: [String: Any] = [:]) -> String {
        var result = template
        for (key, value) in variables {
            result = result.replacingOccurrences(of: "{{\(key)}}", with: "\(value)")
        }
        return result
    }
}
