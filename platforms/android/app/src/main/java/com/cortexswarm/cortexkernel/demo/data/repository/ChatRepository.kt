package com.cortexswarm.cortexkernel.demo.data.repository

import com.cortexswarm.cortexkernel.demo.domain.ChatMessage
import com.cortexswarm.cortexkernel.demo.domain.ExecutionPreferences
import com.cortexswarm.cortexkernel.demo.domain.FunctionInvocationResult
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ModelInfo
import com.cortexswarm.cortexkernel.demo.domain.PluginSummary
import com.cortexswarm.cortexkernel.demo.domain.PromptTemplateSummary
import com.cortexswarm.cortexkernel.demo.domain.RenderedTemplatePreview
import com.cortexswarm.cortexkernel.diagnostics.AgentDiagnostics
import com.cortexswarm.cortexkernel.planning.ToolCallRecord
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
    fun setToolChoiceMode(mode: com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolChoiceMode)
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
}
