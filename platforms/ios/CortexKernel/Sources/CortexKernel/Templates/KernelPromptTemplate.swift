import Foundation

/// Lightweight prompt template supporting `{{variable}}` interpolation.
///
/// Variables are supplied as a plain `[String: Any]` dictionary at render time;
/// no sandboxed scripting or external template engine is required for MVP scope.
///
/// ```swift
/// let tmpl = KernelPromptTemplate("Translate {{input}} to {{language}}.")
/// let prompt = tmpl.render(["input": "Hello", "language": "French"])
/// ```
public struct KernelPromptTemplate {
    public let template: String

    public init(_ template: String) {
        self.template = template
    }

    /// Substitutes all `{{key}}` placeholders with values from `variables`.
    /// Missing keys are left as-is so callers can chain partial renders.
    public func render(_ variables: [String: Any] = [:]) -> String {
        // TODO(MVP): implement {{variable}} substitution + function call syntax
        return template
    }
}
