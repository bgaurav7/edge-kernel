package com.cortexswarm.cortexkernel.demo.data.repository

import com.cortexswarm.cortexkernel.demo.domain.models.ChatMessage
import com.cortexswarm.cortexkernel.demo.domain.models.ExecutionPreferences
import com.cortexswarm.cortexkernel.demo.domain.models.FunctionInvocationResult
import com.cortexswarm.cortexkernel.demo.domain.models.ModelInfo
import com.cortexswarm.cortexkernel.demo.domain.models.PluginSummary
import com.cortexswarm.cortexkernel.demo.domain.models.PromptTemplateSummary
import com.cortexswarm.cortexkernel.demo.domain.models.RenderedTemplatePreview
import com.cortexswarm.cortexkernel.demo.domain.models.ToolCallTimelineEntry
import com.cortexswarm.cortexkernel.demo.domain.models.TurnDiagnostics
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
    val latestDiagnostics: StateFlow<TurnDiagnostics?>

    suspend fun sendMessage(text: String)
    fun stopGeneration()
    fun setStreamingEnabled(enabled: Boolean)
    fun setMaxToolIterations(value: Int)
    fun setShowThinking(enabled: Boolean)
    fun setShowDiagnostics(enabled: Boolean)
    fun clear()
    fun updateInstructions(text: String)
    fun getModelInfo(): ModelInfo
    fun getLatestDiagnostics(): TurnDiagnostics?
    fun getToolCallTimeline(): List<ToolCallTimelineEntry>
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
}
