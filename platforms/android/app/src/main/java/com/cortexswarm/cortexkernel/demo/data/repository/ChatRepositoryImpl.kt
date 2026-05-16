package com.cortexswarm.cortexkernel.demo.data.repository

import com.cortexswarm.cortexkernel.agents.ChatCompletionAgent
import com.cortexswarm.cortexkernel.demo.data.connector.StubConnector
import com.cortexswarm.cortexkernel.demo.domain.models.ChatMessage
import com.cortexswarm.cortexkernel.demo.domain.models.FunctionInvocationResult
import com.cortexswarm.cortexkernel.demo.domain.models.FunctionParameter
import com.cortexswarm.cortexkernel.demo.domain.models.FunctionSummary
import com.cortexswarm.cortexkernel.demo.domain.models.MessageRole
import com.cortexswarm.cortexkernel.demo.domain.models.ModelInfo
import com.cortexswarm.cortexkernel.demo.domain.models.PluginSummary
import com.cortexswarm.cortexkernel.demo.domain.models.PromptTemplateSummary
import com.cortexswarm.cortexkernel.demo.domain.models.RenderedTemplatePreview
import com.cortexswarm.cortexkernel.demo.domain.templates.BuiltInTemplates
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.plugins.FunctionInvocationException
import com.cortexswarm.cortexkernel.plugins.FunctionNotFoundException
import com.cortexswarm.cortexkernel.plugins.FunctionResult
import com.cortexswarm.cortexkernel.plugins.PluginNotFoundException
import com.cortexswarm.cortexkernel.templates.KernelPromptTemplate
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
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

    private val _isStreamingEnabled = MutableStateFlow(true)
    override val isStreamingEnabled: StateFlow<Boolean> = _isStreamingEnabled.asStateFlow()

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
        appendMessage(ChatMessage(role = MessageRole.User, text = prompt))

        if (_isStreamingEnabled.value) {
            sendMessageStreaming(prompt)
        } else {
            sendMessageBlocking(prompt)
        }
    }

    override fun stopGeneration() {
        streamingJob?.cancel()
        streamingJob = null
    }

    override fun setStreamingEnabled(enabled: Boolean) {
        _isStreamingEnabled.value = enabled
    }

    private suspend fun sendMessageBlocking(prompt: String) {
        try {
            val response = withContext(Dispatchers.IO) { agent.invoke(prompt) }
            lastModelId = response.modelId
            appendMessage(ChatMessage(role = MessageRole.Assistant, text = response.text))
        } catch (e: Exception) {
            val message = e.message ?: "Unknown error"
            appendMessage(ChatMessage(role = MessageRole.Assistant, text = "Error: $message", isError = true))
            _error.value = message
        } finally {
            _isLoading.value = false
        }
    }

    private suspend fun sendMessageStreaming(prompt: String) {
        val streamingId = UUID.randomUUID().toString()
        appendMessage(ChatMessage(id = streamingId, role = MessageRole.Assistant, text = "", isStreaming = true))

        try {
            agent.invokeStreaming(prompt)
                .flowOn(Dispatchers.IO)
                .collect { chunk ->
                    if (!chunk.isFinal) {
                        _messages.update { list ->
                            list.map { msg ->
                                if (msg.id == streamingId) msg.copy(text = msg.text + chunk.textDelta) else msg
                            }
                        }
                    } else {
                        lastModelId = chunk.modelId
                        _messages.update { list ->
                            list.map { msg ->
                                if (msg.id == streamingId) msg.copy(isStreaming = false) else msg
                            }
                        }
                    }
                }
        } catch (e: Exception) {
            val message = e.message ?: "Unknown error"
            _messages.update { list ->
                list.map { msg ->
                    if (msg.id == streamingId) {
                        msg.copy(text = if (msg.text.isNotEmpty()) msg.text else "Error: $message", isError = msg.text.isEmpty(), isStreaming = false)
                    } else {
                        msg
                    }
                }
            }
            if (_messages.value.find { it.id == streamingId }?.text?.startsWith("Error:") == true) {
                _error.value = message
            }
        } finally {
            _isLoading.value = false
            streamingJob = null
        }
    }

    override fun clear() {
        agent = buildAgent()
        _messages.value = emptyList()
        _error.value = null
    }

    override fun updateInstructions(text: String) {
        _instructions.value = text.trim().ifBlank { DEFAULT_INSTRUCTIONS }
        clear()
    }

    override fun getModelInfo(): ModelInfo = ModelInfo(
        connectorName = StubConnector.CONNECTOR_NAME,
        modelId = lastModelId ?: StubConnector.MODEL_ID,
        turnCount = _messages.value.count { it.role == MessageRole.Assistant && !it.isError },
    )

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
                    FunctionSummary(
                        name = fn.metadata.name,
                        description = fn.metadata.description,
                        parameters = fn.metadata.parameters.map { param ->
                            FunctionParameter(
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
