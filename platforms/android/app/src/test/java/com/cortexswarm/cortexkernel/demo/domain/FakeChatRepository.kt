package com.cortexswarm.cortexkernel.demo.domain

import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepositoryImpl
import com.cortexswarm.cortexkernel.demo.domain.models.ChatMessage
import com.cortexswarm.cortexkernel.demo.domain.models.ExecutionPreferences
import com.cortexswarm.cortexkernel.demo.domain.models.FunctionInvocationResult
import com.cortexswarm.cortexkernel.demo.domain.models.MessageRole
import com.cortexswarm.cortexkernel.demo.domain.models.ModelInfo
import com.cortexswarm.cortexkernel.demo.domain.models.PluginSummary
import com.cortexswarm.cortexkernel.demo.domain.models.PromptTemplateSummary
import com.cortexswarm.cortexkernel.demo.domain.models.RenderedTemplatePreview
import com.cortexswarm.cortexkernel.demo.domain.models.ToolCallTimelineEntry
import com.cortexswarm.cortexkernel.demo.domain.models.TurnDiagnostics
import com.cortexswarm.cortexkernel.demo.domain.templates.BuiltInTemplates
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeChatRepository : ChatRepository {
    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    override val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    override val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    override val error: StateFlow<String?> = _error.asStateFlow()

    private val _instructions = MutableStateFlow(ChatRepositoryImpl.DEFAULT_INSTRUCTIONS)
    override val instructions: StateFlow<String> = _instructions.asStateFlow()

    private val _selectedTemplate = MutableStateFlow<PromptTemplateSummary?>(null)
    override val selectedTemplate: StateFlow<PromptTemplateSummary?> = _selectedTemplate.asStateFlow()

    private val _templateVariables = MutableStateFlow<Map<String, String>>(emptyMap())
    override val templateVariables: StateFlow<Map<String, String>> = _templateVariables.asStateFlow()

    private val _activeTemplate = MutableStateFlow<PromptTemplateSummary?>(null)
    override val activeTemplate: StateFlow<PromptTemplateSummary?> = _activeTemplate.asStateFlow()

    private val _executionPreferences = MutableStateFlow(ExecutionPreferences())
    override val executionPreferences: StateFlow<ExecutionPreferences> = _executionPreferences.asStateFlow()

    private val _latestDiagnostics = MutableStateFlow<TurnDiagnostics?>(null)
    override val latestDiagnostics: StateFlow<TurnDiagnostics?> = _latestDiagnostics.asStateFlow()

    var sendMessageCalls = 0
    var clearCalls = 0
    var stopGenerationCalls = 0
    var updateInstructionsCalls = 0
    var selectTemplateCalls = 0
    var applyActiveTemplateCalls = 0
    var setPluginEnabledCalls = 0
    var invokePluginFunctionCalls = 0

    private val disabledPlugins = mutableSetOf<String>()
    private val fakePlugins = listOf(
        PluginSummary(
            name = "Echo",
            description = "Echo plugin",
            isEnabled = true,
            functions = emptyList(),
        ),
    )

    override suspend fun sendMessage(text: String) {
        sendMessageCalls++
        _messages.value += ChatMessage(role = MessageRole.User, text = text)
    }

    override fun stopGeneration() {
        stopGenerationCalls++
        _isLoading.value = false
    }

    override fun setStreamingEnabled(enabled: Boolean) {
        _executionPreferences.value = _executionPreferences.value.copy(isStreamingEnabled = enabled)
    }

    override fun setMaxToolIterations(value: Int) {
        _executionPreferences.value = _executionPreferences.value.copy(maxToolIterations = value)
    }

    override fun setShowThinking(enabled: Boolean) {
        _executionPreferences.value = _executionPreferences.value.copy(showThinking = enabled)
    }

    override fun setShowDiagnostics(enabled: Boolean) {
        _executionPreferences.value = _executionPreferences.value.copy(showDiagnostics = enabled)
    }

    override fun clear() {
        clearCalls++
        _messages.value = emptyList()
        _latestDiagnostics.value = null
    }

    override fun updateInstructions(text: String) {
        updateInstructionsCalls++
        _instructions.value = text
        clear()
    }

    override fun getModelInfo(): ModelInfo = ModelInfo(
        connectorName = "Fake",
        modelId = "fake-1",
        turnCount = _messages.value.count { it.role == MessageRole.Assistant },
    )

    override fun getLatestDiagnostics(): TurnDiagnostics? = _latestDiagnostics.value

    override fun getToolCallTimeline(): List<ToolCallTimelineEntry> =
        _latestDiagnostics.value?.toolCalls ?: emptyList()

    override fun dismissError() {
        _error.value = null
    }

    override fun getAvailableTemplates(): List<PromptTemplateSummary> = BuiltInTemplates.all

    override fun getSelectedTemplate(): PromptTemplateSummary? = _selectedTemplate.value

    override fun selectTemplate(templateId: String?) {
        selectTemplateCalls++
        if (templateId == null) {
            _selectedTemplate.value = null
            _templateVariables.value = emptyMap()
            return
        }
        val summary = BuiltInTemplates.all.find { it.id == templateId }
            ?: throw IllegalArgumentException("Unknown template: $templateId")
        _selectedTemplate.value = summary
        _templateVariables.value = summary.variableNames.associateWith { "" }
    }

    override fun updateTemplateVariables(values: Map<String, String>): RenderedTemplatePreview {
        _templateVariables.value = _templateVariables.value + values
        return renderSelectedTemplatePreview()
    }

    override fun renderSelectedTemplatePreview(): RenderedTemplatePreview {
        val selection = _selectedTemplate.value ?: return RenderedTemplatePreview("", false)
        val kernelTemplate = BuiltInTemplates.kernelTemplate(selection.id)
            ?: return RenderedTemplatePreview("", false)
        val text = kernelTemplate.render(_templateVariables.value)
        val hasUnresolved = PLACEHOLDER_REGEX.containsMatchIn(text)
        return RenderedTemplatePreview(text = text, hasUnresolvedPlaceholders = hasUnresolved)
    }

    override fun applyActiveTemplate(): RenderedTemplatePreview {
        val selection = _selectedTemplate.value
            ?: throw IllegalStateException("No template selected")
        val missing = selection.variableNames.filter { _templateVariables.value[it].isNullOrBlank() }
        if (missing.isNotEmpty()) {
            throw IllegalStateException(
                "Fill all template variables before applying: ${missing.joinToString()}",
            )
        }
        applyActiveTemplateCalls++
        val preview = renderSelectedTemplatePreview()
        _activeTemplate.value = selection
        return preview
    }

    override fun getPlugins(): List<PluginSummary> =
        fakePlugins.map { it.copy(isEnabled = it.name !in disabledPlugins) }

    override fun setPluginEnabled(pluginName: String, enabled: Boolean) {
        setPluginEnabledCalls++
        if (enabled) disabledPlugins.remove(pluginName) else disabledPlugins.add(pluginName)
    }

    override suspend fun invokePluginFunction(
        pluginName: String,
        functionName: String,
        arguments: Map<String, String>,
    ): FunctionInvocationResult {
        invokePluginFunctionCalls++
        if (pluginName in disabledPlugins) {
            return FunctionInvocationResult(false, null, "Plugin disabled")
        }
        return FunctionInvocationResult(true, "ok", null)
    }

    companion object {
        private val PLACEHOLDER_REGEX = Regex("""\{\{\w+\}\}""")
    }
}
