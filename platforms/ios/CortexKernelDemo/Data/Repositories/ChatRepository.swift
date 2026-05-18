import CortexKernel
import CortexKernelCore

import Foundation

@MainActor
protocol ChatRepository: AnyObject {
    var messages: [ConversationMessage] { get }
    var isLoading: Bool { get }
    var error: String? { get }
    var instructions: String { get }
    var selectedTemplate: PromptTemplateSummary? { get }
    var templateVariables: [String: String] { get }
    var activeTemplate: PromptTemplateSummary? { get }
    var executionPreferences: ExecutionPreferences { get }
    var latestDiagnostics: AgentDiagnostics? { get }

    func sendMessage(_ text: String) async
    func sendImage(_ imageData: Data, mimeType: String, prompt: String) async
    func sendAudio(_ audioData: Data, mimeType: String, prompt: String) async
    func generateEmbedding(text: String) async throws -> [Float]
    func stopGeneration()
    func setStreamingEnabled(_ enabled: Bool)
    func setMaxToolIterations(_ value: Int)
    func setToolChoiceMode(_ mode: ToolChoiceMode)
    func setJsonModeEnabled(_ enabled: Bool)
    func setShowThinking(_ enabled: Bool)
    func setShowDiagnostics(_ enabled: Bool)
    func clear()
    func updateInstructions(_ text: String)
    func getModelInfo() -> CortexKernelCore.ModelInfo
    func getLatestDiagnostics() -> AgentDiagnostics?
    func getToolCallTimeline() -> [ToolCallRecord]
    func dismissError()

    func getAvailableTemplates() -> [PromptTemplateSummary]
    func getSelectedTemplate() -> PromptTemplateSummary?
    func selectTemplate(_ templateId: String?)
    func updateTemplateVariables(_ values: [String: String]) -> RenderedTemplatePreview
    func renderSelectedTemplatePreview() -> RenderedTemplatePreview
    func applyActiveTemplate() throws -> RenderedTemplatePreview

    func getPlugins() -> [PluginSummary]
    func setPluginEnabled(pluginName: String, enabled: Bool)
    func invokePluginFunction(
        pluginName: String,
        functionName: String,
        arguments: [String: String]
    ) async -> FunctionInvocationResult

    func getSavedUserContext() -> String
    func saveUserContext(_ note: String)
    func recallUserContext()
    func memoryModuleSmokeGreet() -> String
}
