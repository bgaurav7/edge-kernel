import Foundation

/// JSON-schema-style parameter descriptor for tool definitions.
public struct ToolParameterSchema: Sendable {
    public let name: String
    public let description: String
    public let isRequired: Bool

    public init(name: String, description: String = "", isRequired: Bool = true) {
        self.name = name
        self.description = description
        self.isRequired = isRequired
    }
}

/// Callable tool schema exposed to the model.
public struct ToolDefinition: Sendable {
    public let name: String
    public let description: String
    public let parameters: [ToolParameterSchema]

    public init(name: String, description: String = "", parameters: [ToolParameterSchema] = []) {
        self.name = name
        self.description = description
        self.parameters = parameters
    }
}

/// Structured function-call request from the model.
public struct ToolCall: Sendable {
    public let id: String
    public let name: String
    public let arguments: [String: String]

    public init(id: String, name: String, arguments: [String: String]) {
        self.id = id
        self.name = name
        self.arguments = arguments
    }
}

/// Result of a single completion turn — text or tool calls.
public struct InferenceResult: Sendable {
    public let text: String?
    public let toolCalls: [ToolCall]
    public let modelId: String?

    /// Token counts for this turn; nil when the connector does not report usage.
    public let usage: TokenUsage?

    /// Chain-of-thought / reasoning content produced before the final answer;
    /// nil when the connector does not expose thinking output.
    public let thinkingContent: String?

    public var hasToolCalls: Bool { !toolCalls.isEmpty }

    public init(
        text: String? = nil,
        toolCalls: [ToolCall] = [],
        modelId: String? = nil,
        usage: TokenUsage? = nil,
        thinkingContent: String? = nil
    ) {
        self.text = text
        self.toolCalls = toolCalls
        self.modelId = modelId
        self.usage = usage
        self.thinkingContent = thinkingContent
    }
}
