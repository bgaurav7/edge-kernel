import Foundation

/// A declared input variable for a ``KernelPromptTemplate``.
///
/// Use `PromptVariable` when you want to describe template inputs with rich metadata
/// (description, default value, required flag). For simple key-value substitution,
/// pass a plain `[String: Any]` dictionary to ``KernelPromptTemplate/render(_:)``.
///
/// Parity with Android `io.github.bgaurav7.litekernel.templates.PromptVariable`.
public struct PromptVariable: Sendable {
    /// The placeholder key used in the template, e.g. `"city"` for `{{city}}`.
    public let name: String

    /// Human-readable explanation of what this variable represents.
    public let description: String

    /// Fallback value used when the caller does not supply this variable.
    public let defaultValue: String?

    /// Whether the variable must be supplied by the caller. Defaults to `true`.
    public let isRequired: Bool

    public init(
        name: String,
        description: String = "",
        defaultValue: String? = nil,
        isRequired: Bool = true
    ) {
        self.name = name
        self.description = description
        self.defaultValue = defaultValue
        self.isRequired = isRequired
    }
}
