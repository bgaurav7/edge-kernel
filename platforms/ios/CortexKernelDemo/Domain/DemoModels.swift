import CortexKernel
import CortexKernelCore
import Foundation

struct ConversationMessage: Identifiable, Sendable {
    let id: UUID
    let role: ChatRole
    let text: String
    var isError: Bool
    var isStreaming: Bool
    var toolCalls: [ToolCallRecord]
    var thinkingContent: String?
    var imageData: Data?

    init(
        id: UUID = UUID(),
        role: ChatRole,
        text: String,
        isError: Bool = false,
        isStreaming: Bool = false,
        toolCalls: [ToolCallRecord] = [],
        thinkingContent: String? = nil,
        imageData: Data? = nil
    ) {
        self.id = id
        self.role = role
        self.text = text
        self.isError = isError
        self.isStreaming = isStreaming
        self.toolCalls = toolCalls
        self.thinkingContent = thinkingContent
        self.imageData = imageData
    }
}

struct ExecutionPreferences: Sendable {
    var isStreamingEnabled: Bool = true
    var maxToolIterations: Int = 10
    var showThinking: Bool = true
    var showDiagnostics: Bool = true
    var toolChoiceMode: ToolChoiceMode = .auto
    var isJsonModeEnabled: Bool = false
    var executionSettings: ExecutionSettings = makeExecutionSettings()
}

struct PromptTemplateSummary: Equatable, Identifiable {
    var id: String { templateId }
    let templateId: String
    let name: String
    let variableNames: [String]
}

struct RenderedTemplatePreview: Equatable {
    let text: String
    let hasUnresolvedPlaceholders: Bool
}

struct TemplateVariable: Equatable {
    let key: String
    let value: String
}

struct PluginSummary: Equatable, Identifiable {
    var id: String { name }
    let name: String
    let description: String
    let isEnabled: Bool
    let functions: [FunctionSummary]
}

struct FunctionSummary: Equatable, Identifiable {
    var id: String { name }
    let name: String
    let description: String
    let parameters: [FunctionParameter]
}

struct FunctionParameter: Equatable {
    let name: String
    let description: String
    let isRequired: Bool
}

struct FunctionInvocationRequest {
    let pluginName: String
    let functionName: String
    let arguments: [String: String]
}

struct FunctionInvocationResult: Equatable {
    let success: Bool
    let value: String?
    let errorMessage: String?
}
