package com.cortexswarm.cortexkernel.demo.data.repository

import com.cortexswarm.cortexkernel.agents.AgentInvokeOptions
import com.cortexswarm.cortexkernel.agents.ChatCompletionAgent
import com.cortexswarm.cortexkernel.connectors.isFinal
import com.cortexswarm.cortexkernel.demo.data.connector.StubConnector
import com.cortexswarm.cortexkernel.demo.domain.models.ChatMessage
import com.cortexswarm.cortexkernel.demo.domain.models.ExecutionPreferences
import com.cortexswarm.cortexkernel.demo.domain.models.FunctionInvocationResult
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatRole
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ModelInfo
import com.cortexswarm.cortexkernel.demo.domain.models.PluginSummary
import com.cortexswarm.cortexkernel.demo.domain.models.PromptTemplateSummary
import com.cortexswarm.cortexkernel.demo.domain.models.RenderedTemplatePreview
import com.cortexswarm.cortexkernel.diagnostics.AgentDiagnostics
import com.cortexswarm.cortexkernel.demo.domain.templates.BuiltInTemplates
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.plugins.FunctionInvocationException
import com.cortexswarm.cortexkernel.plugins.FunctionNotFoundException
import com.cortexswarm.cortexkernel.plugins.FunctionResult
import com.cortexswarm.cortexkernel.plugins.PluginNotFoundException
import com.cortexswarm.cortexkernel.plugins.PluginRegistry
import com.cortexswarm.cortexkernel.templates.KernelPromptTemplate
import java.util.UUID
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ChatRepositoryImpl(
    private val kernel: CortexKernel,
    private val connector: StubConnector,
) : ChatRepository {

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    override val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    override val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    override val error: StateFlow<String?> = _error.asStateFlow()

    private val _instructions = MutableStateFlow(DEFAULT_INSTRUCTIONS)
    override val instructions: StateFlow<String> = _instructions.asStateFlow()

    private val _selectedTemplate = MutableStateFlow<PromptTemplateSummary?>(null)
    override val selectedTemplate: StateFlow<PromptTemplateSummary?> = _selectedTemplate.asStateFlow()

    private val _templateVariables = MutableStateFlow<Map<String, String>>(emptyMap())
    override val templateVariables: StateFlow<Map<String, String>> = _templateVariables.asStateFlow()

    private val _activeTemplate = MutableStateFlow<PromptTemplateSummary?>(null)
    override val activeTemplate: StateFlow<PromptTemplateSummary?> = _activeTemplate.asStateFlow()

    private val _executionPreferences = MutableStateFlow(ExecutionPreferences())
    override val executionPreferences: StateFlow<ExecutionPreferences> = _executionPreferences.asStateFlow()

    private val _latestDiagnostics = MutableStateFlow<AgentDiagnostics?>(null)
    override val latestDiagnostics: StateFlow<AgentDiagnostics?> = _latestDiagnostics.asStateFlow()

    private val disabledPlugins = mutableSetOf<String>()
    private var agent: ChatCompletionAgent = buildAgent()
    private var lastModelId: String? = StubConnector.MODEL_ID
    private var streamingJob: Job? = null

    override suspend fun sendMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _isLoading.value) return

        val prompt = resolvePrompt(trimmed)
        if (prompt.isBlank()) return

        _isLoading.value = true
        _error.value = null
        appendMessage(ChatMessage(role = ChatRole.USER, text = prompt))

        coroutineScope {
            streamingJob = launch {
                if (_executionPreferences.value.isStreamingEnabled) {
                    sendMessageStreaming(prompt)
                } else {
                    sendMessageBlocking(prompt)
                }
            }
            try {
                streamingJob?.join()
            } catch (_: CancellationException) {
                finalizeCancelledStream()
            }
        }
    }

    override suspend fun sendImage(imageData: ByteArray, mimeType: String, prompt: String) {
        if (_isLoading.value) return
        _isLoading.value = true
        _error.value = null

        // Add to agent history
        agent.history.addUserImage(imageData, mimeType)
        agent.history.addUserMessage(prompt)

        // Sync local demo messages
        _messages.update { 
            it + ChatMessage(role = ChatRole.USER, text = "[Image attached]") + 
                 ChatMessage(role = ChatRole.USER, text = prompt)
        }

        coroutineScope {
            streamingJob = launch {
                if (_executionPreferences.value.isStreamingEnabled) {
                    sendMessageStreaming(prompt)
                } else {
                    sendMessageBlocking(prompt)
                }
            }
            try {
                streamingJob?.join()
            } catch (_: CancellationException) {
                finalizeCancelledStream()
            }
        }
    }

    override fun stopGeneration() {
        streamingJob?.cancel()
    }

    override fun setStreamingEnabled(enabled: Boolean) {
        _executionPreferences.update { it.copy(isStreamingEnabled = enabled) }
    }

    override fun setMaxToolIterations(value: Int) {
        _executionPreferences.update { it.copy(maxToolIterations = value) }
    }

    override fun setToolChoiceMode(mode: com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolChoiceMode) {
        _executionPreferences.update { it.copy(toolChoiceMode = mode) }
    }

    override fun setJsonModeEnabled(enabled: Boolean) {
        _executionPreferences.update { it.copy(isJsonModeEnabled = enabled) }
    }

    override fun setShowThinking(enabled: Boolean) {

        _executionPreferences.update { it.copy(showThinking = enabled) }
    }

    override fun setShowDiagnostics(enabled: Boolean) {
        _executionPreferences.update { it.copy(showDiagnostics = enabled) }
    }

    private suspend fun sendMessageBlocking(prompt: String) {
        try {
            var responseText = ""
            var modelId: String? = null
            var toolLog = emptyList<com.cortexswarm.cortexkernel.planning.ToolCallRecord>()
            agent.validateCapabilities()
            val elapsed = measureTimeMillis {
                val response = withContext(Dispatchers.IO) {
                    agent.invoke(
                        prompt,
                        invokeOptions(),
                        plugins = activePlugins(),
                    )
                }
                responseText = response.text
                modelId = response.modelId
                toolLog = response.toolCallLog
            }
            publishAssistantTurn(prompt, responseText, modelId, toolLog, elapsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleSendError(e)
        } finally {
            _isLoading.value = false
            streamingJob = null
        }
    }

    private suspend fun sendMessageStreaming(prompt: String) {
        val streamingId = UUID.randomUUID().toString()
        appendMessage(ChatMessage(id = streamingId, role = ChatRole.ASSISTANT, text = "", isStreaming = true))
        // Cache the index once — O(1) per-chunk updates instead of O(n) list.map.
        val streamingIdx = _messages.value.size - 1
        val startedAt = System.currentTimeMillis()

        try {
            agent.validateCapabilities()
            var finalModelId: String? = null
            withContext(Dispatchers.IO) {
                agent.invokeStreaming(
                    prompt,
                    invokeOptions(),
                    plugins = activePlugins(),
                ).flowOn(Dispatchers.IO).collect { chunk ->
                    if (!chunk.isFinal) {
                        _messages.update { list ->
                            if (streamingIdx in list.indices) {
                                val updated = list.toMutableList()
                                updated[streamingIdx] = updated[streamingIdx]
                                    .copy(text = updated[streamingIdx].text + chunk.text)
                                updated
                            } else {
                                list
                            }
                        }
                    } else {
                        finalModelId = chunk.metadata["model_id"]
                    }
                }
            }
            val rawText = if (streamingIdx in _messages.value.indices) {
                _messages.value[streamingIdx].text
            } else {
                ""
            }
            val elapsed = System.currentTimeMillis() - startedAt
            val timeline = ToolCallMapper.map(agent.lastToolCallLog, elapsed)
            val (visible, thinking) = ResponseParser.extractThinking(rawText)
            _messages.update { list ->
                if (streamingIdx in list.indices) {
                    val updated = list.toMutableList()
                    updated[streamingIdx] = updated[streamingIdx].copy(
                        text = visible,
                        isStreaming = false,
                        toolCalls = timeline,
                        thinkingContent = thinking,
                    )
                    updated
                } else {
                    list
                }
            }
            lastModelId = finalModelId
            recordDiagnostics(prompt, visible, timeline, thinking, elapsed, finalModelId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleStreamingError(streamingId, e)
        } finally {
            _isLoading.value = false
            streamingJob = null
        }
    }

    private fun publishAssistantTurn(
        prompt: String,
        rawText: String,
        modelId: String?,
        toolLog: List<com.cortexswarm.cortexkernel.planning.ToolCallRecord>,
        elapsedMs: Long,
    ) {
        lastModelId = modelId
        val timeline = ToolCallMapper.map(toolLog, elapsedMs)
        val usage = com.cortexswarm.com.cortexswarm.cortexkernel.core.TokenUsage(
            promptTokens = ResponseParser.estimateTokens(prompt),
            completionTokens = ResponseParser.estimateTokens(rawText),
            totalTokens = ResponseParser.estimateTokens(prompt) + ResponseParser.estimateTokens(rawText),
        )
        _latestDiagnostics.value = AgentDiagnostics(
            usage = usage,
            thinking = ResponseParser.extractThinking(rawText).second,
            timings = com.cortexswarm.cortexkernel.diagnostics.ExecutionTimings(elapsedMs, 1),
            toolCalls = timeline,
            modelInfo = modelId?.let { ModelInfo(it, emptyMap()) },
        )
        val (visible, thinking) = ResponseParser.extractThinking(rawText)
        appendMessage(
            ChatMessage(
                role = ChatRole.ASSISTANT,
                text = visible,
                toolCalls = timeline,
                thinkingContent = thinking,
            ),
        )
    }

    private fun recordDiagnostics(
        prompt: String,
        text: String,
        timeline: List<com.cortexswarm.cortexkernel.planning.ToolCallRecord>,
        thinking: String?,
        elapsedMs: Long,
        modelId: String?,
    ) {
        val usage = com.cortexswarm.com.cortexswarm.cortexkernel.core.TokenUsage(
            promptTokens = ResponseParser.estimateTokens(prompt),
            completionTokens = ResponseParser.estimateTokens(text),
            totalTokens = ResponseParser.estimateTokens(prompt) + ResponseParser.estimateTokens(text),
        )
        _latestDiagnostics.value = AgentDiagnostics(
            usage = usage,
            thinking = thinking,
            timings = com.cortexswarm.cortexkernel.diagnostics.ExecutionTimings(elapsedMs, 1),
            toolCalls = timeline,
            modelInfo = modelId?.let { ModelInfo(it, emptyMap()) },
        )
    }

    private fun finalizeCancelledStream() {
        _messages.update { list ->
            list.map { msg ->
                if (msg.isStreaming) msg.copy(isStreaming = false) else msg
            }
        }
        _isLoading.value = false
        streamingJob = null
    }

    private fun handleSendError(e: Exception) {
        val message = e.message ?: "Unknown error"
        appendMessage(ChatMessage(role = ChatRole.ASSISTANT, text = "Error: $message", isError = true))
        _error.value = message
    }

    private fun handleStreamingError(streamingId: String, e: Exception) {
        val message = e.message ?: "Unknown error"
        _messages.update { list ->
            list.map { msg ->
                if (msg.id == streamingId) {
                    msg.copy(
                        text = if (msg.text.isNotEmpty()) msg.text else "Error: $message",
                        isError = msg.text.isEmpty(),
                        isStreaming = false,
                    )
                } else {
                    msg
                }
            }
        }
        if (_messages.value.find { it.id == streamingId }?.text?.startsWith("Error:") == true) {
            _error.value = message
        }
    }

    override fun clear() {
        streamingJob?.cancel()
        streamingJob = null
        agent = buildAgent()
        _messages.value = emptyList()
        _error.value = null
        _latestDiagnostics.value = null
    }

    override fun updateInstructions(text: String) {
        _instructions.value = text.trim().ifBlank { DEFAULT_INSTRUCTIONS }
        clear()
    }

    override fun getModelInfo(): ModelInfo = ModelInfo(
        modelId = lastModelId ?: StubConnector.MODEL_ID,
        attributes = mapOf(
            "connector_name" to StubConnector.CONNECTOR_NAME,
            "model_name" to StubConnector.MODEL_NAME,
            "model_family" to StubConnector.MODEL_FAMILY,
            "backend" to StubConnector.BACKEND,
            "context_window" to StubConnector.CONTEXT_WINDOW.toString(),
            "supported_modalities" to "text"
        )
    )

    override fun getLatestDiagnostics(): AgentDiagnostics? = _latestDiagnostics.value

    override fun getToolCallTimeline(): List<com.cortexswarm.cortexkernel.planning.ToolCallRecord> =
        _latestDiagnostics.value?.toolCalls
            ?: _messages.value.lastOrNull { it.role == ChatRole.ASSISTANT }?.toolCalls
            ?: emptyList()

    override fun dismissError() {
        _error.value = null
    }

    override fun getAvailableTemplates(): List<PromptTemplateSummary> = BuiltInTemplates.all

    override fun getSelectedTemplate(): PromptTemplateSummary? = _selectedTemplate.value

    override fun selectTemplate(templateId: String?) {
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
        return renderPreview(_selectedTemplate.value, _templateVariables.value)
    }

    override fun renderSelectedTemplatePreview(): RenderedTemplatePreview =
        renderPreview(_selectedTemplate.value, _templateVariables.value)

    override fun applyActiveTemplate(): RenderedTemplatePreview {
        val selection = _selectedTemplate.value
            ?: throw IllegalStateException("No template selected")
        val missing = selection.variableNames.filter { _templateVariables.value[it].isNullOrBlank() }
        if (missing.isNotEmpty()) {
            throw IllegalStateException(
                "Fill all template variables before applying: ${missing.joinToString()}",
            )
        }
        val preview = renderPreview(selection, _templateVariables.value)
        _activeTemplate.value = selection
        return preview
    }

    override fun getPlugins(): List<PluginSummary> =
        kernel.plugins.allPlugins.map { plugin ->
            PluginSummary(
                name = plugin.name,
                description = plugin.description,
                isEnabled = plugin.name !in disabledPlugins,
                functions = plugin.functions.values.map { fn ->
                    com.cortexswarm.cortexkernel.demo.domain.models.FunctionSummary(
                        name = fn.metadata.name,
                        description = fn.metadata.description,
                        parameters = fn.metadata.parameters.map { param ->
                            com.cortexswarm.cortexkernel.demo.domain.models.FunctionParameter(
                                name = param.name,
                                description = param.description,
                                isRequired = param.isRequired,
                            )
                        },
                    )
                },
            )
        }

    override fun setPluginEnabled(pluginName: String, enabled: Boolean) {
        if (enabled) {
            disabledPlugins.remove(pluginName)
        } else {
            disabledPlugins.add(pluginName)
        }
    }

    override suspend fun invokePluginFunction(
        pluginName: String,
        functionName: String,
        arguments: Map<String, String>,
    ): FunctionInvocationResult {
        if (pluginName in disabledPlugins) {
            return FunctionInvocationResult(
                success = false,
                value = null,
                errorMessage = "Plugin \"$pluginName\" is disabled",
            )
        }
        val fn = kernel.plugins.getFunction(pluginName, functionName)
            ?: return FunctionInvocationResult(
                success = false,
                value = null,
                errorMessage = "Function not found: $pluginName.$functionName",
            )
        val missing = fn.metadata.parameters
            .filter { it.isRequired }
            .map { it.name }
            .filter { arguments[it].isNullOrBlank() }
        if (missing.isNotEmpty()) {
            return FunctionInvocationResult(
                success = false,
                value = null,
                errorMessage = "Missing required parameters: ${missing.joinToString()}",
            )
        }
        return try {
            when (val result = kernel.invokeFunction(pluginName, functionName, arguments)) {
                is FunctionResult.Success -> FunctionInvocationResult(
                    success = true,
                    value = result.value,
                    errorMessage = null,
                )
                is FunctionResult.Error -> FunctionInvocationResult(
                    success = false,
                    value = null,
                    errorMessage = result.message,
                )
            }
        } catch (e: PluginNotFoundException) {
            FunctionInvocationResult(success = false, value = null, errorMessage = e.message)
        } catch (e: FunctionNotFoundException) {
            FunctionInvocationResult(success = false, value = null, errorMessage = e.message)
        } catch (e: FunctionInvocationException) {
            FunctionInvocationResult(success = false, value = null, errorMessage = e.message)
        }
    }

    private fun invokeOptions(): AgentInvokeOptions {
        val prefs = _executionPreferences.value
        val settings = ExecutionSettings(
            toolChoice = if (prefs.toolChoiceMode == com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolChoiceMode.AUTO) null else com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolChoice(prefs.toolChoiceMode),
            constrainedDecoding = if (prefs.isJsonModeEnabled) com.cortexswarm.cortexkernel.connectors.jsonDecoding() else null
        )
        return AgentInvokeOptions(
            executionSettings = settings,
            maxToolIterations = prefs.maxToolIterations,
        )
    }

    private fun activePlugins(): PluginRegistry {
        val filtered = PluginRegistry()
        kernel.plugins.allPlugins
            .filter { it.name !in disabledPlugins }
            .forEach { filtered.add(it) }
        return filtered
    }

    private fun resolvePrompt(userText: String): String {
        val active = _activeTemplate.value ?: return userText
        val kernelTemplate = BuiltInTemplates.kernelTemplate(active.id) ?: return userText
        val vars = _templateVariables.value.toMutableMap()
        kernelTemplate.variables.forEach { key ->
            if (vars[key].isNullOrBlank() && key in CHAT_VARIABLE_KEYS) {
                vars[key] = userText
            }
        }
        val rendered = renderKernelTemplate(kernelTemplate, vars)
        return if (rendered.hasUnresolvedPlaceholders && userText.isNotBlank()) {
            rendered.text.replace(PLACEHOLDER_REGEX, userText)
        } else {
            rendered.text
        }
    }

    private fun renderPreview(
        selection: PromptTemplateSummary?,
        variables: Map<String, String>,
    ): RenderedTemplatePreview {
        if (selection == null) return RenderedTemplatePreview(text = "", hasUnresolvedPlaceholders = false)
        val kernelTemplate = BuiltInTemplates.kernelTemplate(selection.id)
            ?: return RenderedTemplatePreview(text = "", hasUnresolvedPlaceholders = false)
        return renderKernelTemplate(kernelTemplate, variables)
    }

    private fun renderKernelTemplate(
        template: KernelPromptTemplate,
        variables: Map<String, String>,
    ): RenderedTemplatePreview {
        val text = template.render(variables)
        return RenderedTemplatePreview(
            text = text,
            hasUnresolvedPlaceholders = PLACEHOLDER_REGEX.containsMatchIn(text),
        )
    }

    private fun appendMessage(message: ChatMessage) {
        _messages.update { it + message }
    }

    private fun buildAgent() = ChatCompletionAgent(
        kernel = kernel,
        instructions = _instructions.value,
    )

    companion object {
        const val DEFAULT_INSTRUCTIONS = "You are a helpful assistant."
        private val CHAT_VARIABLE_KEYS = setOf("text", "input", "message", "code")
        private val PLACEHOLDER_REGEX = Regex("""\{\{\w+\}\}""")
    }
}
