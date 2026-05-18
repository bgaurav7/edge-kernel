import Foundation

/// Lightweight prompt template supporting `{{variable}}` interpolation.
///
/// Variables are supplied as a plain `[String: Any]` dictionary at render time.
/// Missing keys are left as-is (`{{key}}`), so callers can chain partial renders
/// or detect unfilled variables.
///
/// Prefer the shorthand factory for anonymous templates:
/// ```swift
/// let t = KernelPromptTemplate.from("Translate {{input}} to {{language}}.")
/// ```
///
/// Or use the full initialiser when a name is meaningful:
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

    /// Creates a ``KernelPromptTemplate`` from a raw template string with an auto-generated name.
    ///
    /// Equivalent to `KernelPromptTemplate(template: templateString)` but reads more naturally
    /// when a named template isn't needed:
    /// ```swift
    /// let t = KernelPromptTemplate.from("Hello {{name}}, you are {{age}} years old.")
    /// ```
    public static func from(_ template: String) -> KernelPromptTemplate {
        KernelPromptTemplate(template: template)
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

    /// Variable names in `template` still unresolved after `render`.
    public func missingVariables(_ variables: [String: Any] = [:]) -> [String] {
        let rendered = render(variables)
        return self.variables.filter { rendered.contains("{{\($0)}}") }
    }

    /// Throws ``TemplateValidationError`` when required variables are missing.
    public func validate(_ variables: [String: Any] = [:]) throws {
        let missing = missingVariables(variables)
        guard missing.isEmpty else {
            let placeholders = missing.map { "{{\($0)}}" }.joined(separator: ", ")
            throw TemplateValidationError(
                "Missing required template variables: \(missing.joined(separator: ", ")). " +
                    "Provide values for: \(placeholders)."
            )
        }
    }

    /// Renders after validation; throws ``TemplateValidationError`` on missing keys.
    public func renderStrict(_ variables: [String: Any] = [:]) throws -> String {
        try validate(variables)
        return render(variables)
    }
}
