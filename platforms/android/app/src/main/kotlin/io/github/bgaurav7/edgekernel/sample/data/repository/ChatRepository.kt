package io.github.bgaurav7.edgekernel.sample.data.repository

import io.github.bgaurav7.edgekernel.sample.domain.ChatMessage
import io.github.bgaurav7.edgekernel.sample.domain.ExecutionPreferences
import io.github.bgaurav7.edgekernel.sample.domain.FunctionInvocationResult
import io.github.bgaurav7.edgekernel.connectors.ModelInfo
import io.github.bgaurav7.edgekernel.sample.domain.PluginSummary
import io.github.bgaurav7.edgekernel.sample.domain.PromptTemplateSummary
import io.github.bgaurav7.edgekernel.sample.domain.RenderedTemplatePreview
import io.github.bgaurav7.edgekernel.diagnostics.AgentDiagnostics
import io.github.bgaurav7.edgekernel.planning.ToolCallRecord
import kotlinx.coroutines.flow.StateFlow

interface ChatRepository {
    val messages: StateFlow<List<ChatMessage>>
    val isLoading: StateFlow<Boolean>
    val error: StateFlow<String?>
    val instructions: StateFlow<String>
    val selectedTemplate: StateFlow<PromptTemplateSummary?>
    val templateVariables: StateFlow<Map<String, String>>
    val activeTemplate: StateFlow<PromptTemplateSummary?>
    val executionPreferences: StateFlow<ExecutionPreferences>
    val latestDiagnostics: StateFlow<AgentDiagnostics?>

    suspend fun sendMessage(text: String)
    suspend fun sendImage(imageData: ByteArray, mimeType: String, prompt: String)
    suspend fun sendAudio(audioData: ByteArray, mimeType: String, prompt: String)
    fun stopGeneration()
    fun setStreamingEnabled(enabled: Boolean)
    fun setMaxToolIterations(value: Int)
    fun setToolChoiceMode(mode: io.github.bgaurav7.edgekernel.connectors.ToolChoiceMode)
    fun setJsonModeEnabled(enabled: Boolean)
    fun setShowThinking(enabled: Boolean)
    fun setShowDiagnostics(enabled: Boolean)
    fun clear()
    fun updateInstructions(text: String)
    fun getModelInfo(): ModelInfo
    fun getLatestDiagnostics(): AgentDiagnostics?
    fun getToolCallTimeline(): List<ToolCallRecord>
    fun dismissError()

    fun getAvailableTemplates(): List<PromptTemplateSummary>
    fun getSelectedTemplate(): PromptTemplateSummary?
    fun selectTemplate(templateId: String?)
    fun updateTemplateVariables(values: Map<String, String>): RenderedTemplatePreview
    fun renderSelectedTemplatePreview(): RenderedTemplatePreview
    fun applyActiveTemplate(): RenderedTemplatePreview

    fun getPlugins(): List<PluginSummary>
    fun setPluginEnabled(pluginName: String, enabled: Boolean)
    suspend fun invokePluginFunction(
        pluginName: String,
        functionName: String,
        arguments: Map<String, String>,
    ): FunctionInvocationResult

    suspend fun generateEmbedding(text: String): List<Float>

    fun getSavedUserContext(): String
    fun saveUserContext(note: String)
    fun recallUserContext()
    fun memoryModuleSmokeGreet(): String
}
