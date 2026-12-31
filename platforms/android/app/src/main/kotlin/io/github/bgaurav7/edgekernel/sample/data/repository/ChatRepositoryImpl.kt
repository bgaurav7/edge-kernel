package io.github.bgaurav7.edgekernel.sample.data.repository

import io.github.bgaurav7.edgekernel.agents.AgentInvokeOptions
import io.github.bgaurav7.edgekernel.agents.ChatCompletionAgent
import io.github.bgaurav7.edgekernel.connectors.ChatCompletionConnector
import io.github.bgaurav7.edgekernel.connectors.defaultExecutionSettings
import io.github.bgaurav7.edgekernel.connectors.jsonDecoding
import io.github.bgaurav7.edgekernel.sample.data.ChatThread
import io.github.bgaurav7.edgekernel.sample.data.UserContextStore
import io.github.bgaurav7.edgekernel.sample.data.connector.ModelNotStagedException
import io.github.bgaurav7.edgekernel.core.memory.LanguageCode
import io.github.bgaurav7.edgekernel.memory.inmemory.MemoryConnectorFactory
import io.github.bgaurav7.edgekernel.sample.domain.ChatMessage
import io.github.bgaurav7.edgekernel.sample.domain.ExecutionPreferences
import io.github.bgaurav7.edgekernel.sample.domain.FunctionInvocationResult
import io.github.bgaurav7.edgekernel.sample.domain.FunctionParameter
import io.github.bgaurav7.edgekernel.sample.domain.FunctionSummary
import io.github.bgaurav7.edgekernel.sample.domain.PluginSummary
import io.github.bgaurav7.edgekernel.sample.domain.PromptTemplateSummary
import io.github.bgaurav7.edgekernel.sample.domain.RenderedTemplatePreview
import io.github.bgaurav7.edgekernel.connectors.ChatRole
import io.github.bgaurav7.edgekernel.connectors.ModelInfo
import io.github.bgaurav7.edgekernel.connectors.TokenUsage
import io.github.bgaurav7.edgekernel.sample.domain.templates.BuiltInTemplates
import io.github.bgaurav7.edgekernel.diagnostics.AgentDiagnostics
import io.github.bgaurav7.edgekernel.diagnostics.ExecutionTimings
import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.planning.ToolCallRecord
import io.github.bgaurav7.edgekernel.plugins.FunctionInvocationException
import io.github.bgaurav7.edgekernel.plugins.FunctionNotFoundException
import io.github.bgaurav7.edgekernel.plugins.FunctionResult
import io.github.bgaurav7.edgekernel.plugins.PluginNotFoundException
import io.github.bgaurav7.edgekernel.plugins.PluginRegistry
import io.github.bgaurav7.edgekernel.templates.KernelPromptTemplate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlin.system.measureTimeMillis

class ChatRepositoryImpl(
    private val newThread: () -> ChatThread,
    private val userContextStore: UserContextStore,
) : ChatRepository {

    private var current = newThread()
    private val kernel: Kernel get() = current.kernel
    private var agent = newAgent(DEFAULT_INSTRUCTIONS)

    private fun newAgent(instructions: String) = ChatCompletionAgent(
        kernel = kernel,
        instructions = instructions,
        history = current.thread.history,
    )

    /** A new conversation: close the old thread and start a clean one. */
    private fun startNewThread() {
        current.close()
        current = newThread()
        agent = newAgent(_instructions.value)
    }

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

    private var streamingJob: Job? = null
    private var lastModelId: String? = null
    private val disabledPlugins = mutableSetOf<String>()

    override suspend fun sendMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _isLoading.value) return

        val prompt = resolvePrompt(trimmed)
        if (prompt.isBlank()) return

        _isLoading.value = true
        _error.value = null
        appendMessage(ChatMessage(role = ChatRole.USER, text = prompt))

        try {
            if (_executionPreferences.value.isStreamingEnabled) {
                sendMessageStreaming(prompt)
            } else {
                sendMessageBlocking(prompt)
            }
        } catch (e: CancellationException) {
            finalizeCancelledStream()
            throw e
        }
    }

    override suspend fun sendImage(imageData: ByteArray, mimeType: String, prompt: String) {
        if (_isLoading.value) return
        _isLoading.value = true
        _error.value = null

        // Add to agent history. Only the image goes here: sendMessageStreaming/
        // sendMessageBlocking below add the prompt text via agent.invoke*.
        agent.history.addUserImage(imageData, mimeType)

        // Sync local sample messages
        _messages.update { 
            it + ChatMessage(role = ChatRole.USER, text = "[Image attached]", imageBytes = imageData) + 
                 ChatMessage(role = ChatRole.USER, text = prompt)
        }

        try {
            if (_executionPreferences.value.isStreamingEnabled) {
                sendMessageStreaming(prompt)
            } else {
                sendMessageBlocking(prompt)
            }
        } catch (e: CancellationException) {
            finalizeCancelledStream()
            throw e
        }
    }

    private suspend fun sendMessageBlocking(prompt: String) {
        try {
            var responseText = ""
            var modelId: String? = null
            var toolLog = emptyList<ToolCallRecord>()
            agent.validateCapabilities()
            val elapsed = measureTimeMillis {
                val response = withContext(Dispatchers.IO) {
                    agent.invoke(
                        prompt,
                        invokeOptions(),
                        activePlugins(),
                    )
                }
                responseText = response.text
                modelId = response.modelId
                toolLog = response.toolCallLog
            }
            publishAssistantTurn(prompt, responseText, modelId, toolLog, elapsed)
        } catch (e: Exception) {
            if (e !is CancellationException) {
                _error.value = e.message ?: "Unknown error"
            }
        } finally {
            _isLoading.value = false
        }
    }

    private suspend fun sendMessageStreaming(prompt: String) {
        streamingJob = currentCoroutineContext()[Job]
        var streamingIdx = -1
        _messages.update { list ->
            streamingIdx = list.size
            list + ChatMessage(role = ChatRole.ASSISTANT, text = "", isStreaming = true)
        }
        val startedAt = System.currentTimeMillis()

        try {
            agent.validateCapabilities()
            var finalModelId: String? = null
            withContext(Dispatchers.IO) {
                agent.invokeStreaming(
                    prompt,
                    invokeOptions(),
                    activePlugins(),
                ).collect { chunk ->
                    if (chunk.text.isEmpty()) return@collect
                    val idx = streamingIdx
                    _messages.update { list ->
                        if (idx !in list.indices) return@update list
                        val updated = list.toMutableList()
                        val current = updated[idx]
                        updated[idx] = current.copy(text = current.text + chunk.text)
                        updated
                    }
                }
            }
            finalModelId = kernel.getRequiredService<ChatCompletionConnector>().fetchModelInfo().modelId
            lastModelId = finalModelId

            val elapsed = System.currentTimeMillis() - startedAt
            val finalMsg = _messages.value[streamingIdx]
            val toolLog = agent.lastToolCallLog
            recordDiagnostics(prompt, finalMsg.text, toolLog, finalMsg.thinkingContent, elapsed, finalModelId)

            val (visible, thinking) = ChatResponseParsing.extractThinking(finalMsg.text)
            _messages.update { list ->
                val updated = list.toMutableList()
                updated[streamingIdx] = updated[streamingIdx].copy(
                    isStreaming = false,
                    text = visible,
                    toolCalls = toolLog,
                    thinkingContent = thinking,
                )
                updated
            }
        } catch (e: Exception) {
            if (e !is CancellationException) {
                _error.value = e.message ?: "Unknown error"
                _messages.update { it.filterIndexed { i, _ -> i != streamingIdx } }
            }
        } finally {
            _isLoading.value = false
        }
    }

    private fun publishAssistantTurn(
        prompt: String,
        rawText: String,
        modelId: String?,
        toolLog: List<ToolCallRecord>,
        elapsedMs: Long,
    ) {
        lastModelId = modelId
        val usage = TokenUsage(
            promptTokens = ChatResponseParsing.estimateTokens(prompt),
            completionTokens = ChatResponseParsing.estimateTokens(rawText),
            totalTokens = ChatResponseParsing.estimateTokens(prompt) + ChatResponseParsing.estimateTokens(rawText),
        )
        _latestDiagnostics.value = AgentDiagnostics(
            usage = usage,
            thinking = ChatResponseParsing.extractThinking(rawText).second,
            timings = ExecutionTimings(elapsedMs, 1),
            toolCalls = toolLog,
            modelInfo = modelId?.let { ModelInfo(it, emptyMap()) },
        )
        val (visible, thinking) = ChatResponseParsing.extractThinking(rawText)
        appendMessage(
            ChatMessage(
                role = ChatRole.ASSISTANT,
                text = visible,
                toolCalls = toolLog,
                thinkingContent = thinking,
            ),
        )
    }

    private fun recordDiagnostics(
        prompt: String,
        text: String,
        timeline: List<ToolCallRecord>,
        thinking: String?,
        elapsedMs: Long,
        modelId: String?,
    ) {
        val usage = TokenUsage(
            promptTokens = ChatResponseParsing.estimateTokens(prompt),
            completionTokens = ChatResponseParsing.estimateTokens(text),
            totalTokens = ChatResponseParsing.estimateTokens(prompt) + ChatResponseParsing.estimateTokens(text),
        )
        _latestDiagnostics.value = AgentDiagnostics(
            usage = usage,
            thinking = thinking,
            timings = ExecutionTimings(elapsedMs, 1),
            toolCalls = timeline,
            modelInfo = modelId?.let { ModelInfo(it, emptyMap()) },
        )
    }

    private fun finalizeCancelledStream() {
        _messages.update { list ->
            val updated = list.toMutableList()
            if (updated.isNotEmpty() && updated.last().isStreaming) {
                val last = updated.removeAt(updated.size - 1)
                if (last.text.isNotBlank()) {
                    updated.add(last.copy(isStreaming = false))
                }
            }
            updated
        }
        _isLoading.value = false
    }

    override fun stopGeneration() {
        // Cancel at the session so blocking runCompletion() calls also stop, and only this chat's.
        current.thread.cancel()
        streamingJob?.cancel()
    }

    override fun setStreamingEnabled(enabled: Boolean) {
        _executionPreferences.update { it.copy(isStreamingEnabled = enabled) }
    }

    override fun setMaxToolIterations(value: Int) {
        _executionPreferences.update { it.copy(maxToolIterations = value) }
    }

    override fun setToolChoiceMode(mode: io.github.bgaurav7.edgekernel.connectors.ToolChoiceMode) {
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

    override fun clear() {
        stopGeneration()
        startNewThread()
        _messages.value = emptyList()
        _latestDiagnostics.value = null
    }

    override fun updateInstructions(text: String) {
        _instructions.value = text
        clear()
    }

    override fun getModelInfo(): ModelInfo = try {
        kernel.getRequiredService<ChatCompletionConnector>().fetchModelInfo()
    } catch (e: ModelNotStagedException) {
        ModelInfo(
            modelId = "model-not-staged",
            attributes = mapOf(
                "error" to (e.message ?: "Model not staged"),
                "hint" to "Run `make dev a` from the edge-kernel repo to install the LiteRT-LM model.",
            ),
        )
    } catch (_: Exception) {
        ModelInfo(
            modelId = lastModelId ?: "unknown",
            attributes = emptyMap(),
        )
    }

    override fun getLatestDiagnostics(): AgentDiagnostics? = _latestDiagnostics.value

    override fun getToolCallTimeline(): List<ToolCallRecord> = 
        _latestDiagnostics.value?.toolCalls ?: emptyList()

    override fun dismissError() {
        _error.value = null
    }

    override fun getAvailableTemplates(): List<PromptTemplateSummary> =
        BuiltInTemplates.all

    override fun getSelectedTemplate(): PromptTemplateSummary? = _selectedTemplate.value

    override fun selectTemplate(templateId: String?) {
        val summary = templateId?.let { id -> getAvailableTemplates().find { it.id == id } }
        _selectedTemplate.value = summary
        _templateVariables.value = emptyMap()
    }

    override fun updateTemplateVariables(values: Map<String, String>): RenderedTemplatePreview {
        _templateVariables.update { it + values }
        return renderSelectedTemplatePreview()
    }

    override fun renderSelectedTemplatePreview(): RenderedTemplatePreview {
        val selected = _selectedTemplate.value ?: return RenderedTemplatePreview("", false)
        val template = BuiltInTemplates.kernelTemplate(selected.id) ?: return RenderedTemplatePreview("", false)
        val rendered = template.render(_templateVariables.value)
        val hasUnresolved = PLACEHOLDER_REGEX.containsMatchIn(rendered)
        return RenderedTemplatePreview(rendered, hasUnresolved)
    }

    override fun applyActiveTemplate(): RenderedTemplatePreview {
        val preview = renderSelectedTemplatePreview()
        _activeTemplate.value = _selectedTemplate.value
        return preview
    }

    override fun getPlugins(): List<PluginSummary> {
        return kernel.plugins.allPlugins.map { plugin ->
            PluginSummary(
                name = plugin.name,
                description = plugin.description,
                isEnabled = plugin.name !in disabledPlugins,
                functions = kernel.plugins.allFunctions()
                    .filter { it.pluginName == plugin.name }
                    .map { fn ->
                    FunctionSummary(
                        name = fn.name,
                        description = fn.description,
                        parameters = fn.parameters.map { p ->
                            FunctionParameter(
                                name = p.name,
                                description = p.description,
                                isRequired = p.isRequired,
                            )
                        }
                    )
                }
            )
        }
    }

    override fun setPluginEnabled(pluginName: String, enabled: Boolean) {
        if (enabled) disabledPlugins.remove(pluginName)
        else disabledPlugins.add(pluginName)
    }

    override suspend fun generateEmbedding(text: String): List<Float> =
        withContext(Dispatchers.IO) { kernel.generateEmbedding(text) }

    override suspend fun sendAudio(audioData: ByteArray, mimeType: String, prompt: String) {
        if (_isLoading.value) return
        _isLoading.value = true
        _error.value = null
        agent.history.addUserAudio(audioData)
        _messages.update {
            it + ChatMessage(role = ChatRole.USER, text = "[Audio attached]") +
                ChatMessage(role = ChatRole.USER, text = prompt)
        }
        try {
            if (_executionPreferences.value.isStreamingEnabled) {
                sendMessageStreaming(prompt)
            } else {
                sendMessageBlocking(prompt)
            }
        } catch (e: CancellationException) {
            finalizeCancelledStream()
            throw e
        }
    }

    override suspend fun invokePluginFunction(
        pluginName: String,
        functionName: String,
        arguments: Map<String, String>,
    ): FunctionInvocationResult {
        return try {
            val result = withContext(Dispatchers.IO) {
                val fn = kernel.plugins.getFunction(pluginName, functionName)
                    ?: throw if (kernel.plugins.getPlugin(pluginName) == null) {
                        PluginNotFoundException(pluginName)
                    } else {
                        FunctionNotFoundException(pluginName, functionName)
                    }
                fn.invoke(arguments)
            }
            when (result) {
                is io.github.bgaurav7.edgekernel.plugins.FunctionResult.Success ->
                    FunctionInvocationResult(success = true, value = result.value, errorMessage = null)
                is io.github.bgaurav7.edgekernel.plugins.FunctionResult.Error ->
                    FunctionInvocationResult(success = false, value = null, errorMessage = result.message)
            }
        } catch (e: Exception) {
            FunctionInvocationResult(success = false, value = null, errorMessage = e.message ?: "Unknown error")
        }
    }

    private fun appendMessage(message: ChatMessage) {
        _messages.update { it + message }
    }

    private fun invokeOptions(): AgentInvokeOptions {
        val prefs = _executionPreferences.value
        val settings = defaultExecutionSettings()
        if (prefs.toolChoiceMode != io.github.bgaurav7.edgekernel.connectors.ToolChoiceMode.AUTO) {
            settings.toolChoice = io.github.bgaurav7.edgekernel.connectors.ToolChoice(prefs.toolChoiceMode)
        }
        if (prefs.isJsonModeEnabled) {
            settings.constrainedDecoding = jsonDecoding()
        }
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
        return kernelTemplate.render(vars)
    }

    override fun getSavedUserContext(): String = userContextStore.load().orEmpty()

    override fun saveUserContext(note: String) {
        userContextStore.save(note)
    }

    override fun recallUserContext() {
        val saved = userContextStore.load() ?: return
        val block = "User context (recalled):\n$saved\n\n"
        val base = _instructions.value.removePrefix(block)
        _instructions.value = block + base
        startNewThread()
    }

    override fun memoryModuleSmokeGreet(): String {
        MemoryConnectorFactory.ensureNativeLibrariesLoaded()
        return MemoryConnectorFactory.memory("sample").greet(LanguageCode.EN)
    }

    companion object {
        const val DEFAULT_INSTRUCTIONS = "You are a helpful assistant."
        private val CHAT_VARIABLE_KEYS = setOf("text", "input", "message", "code")
        private val PLACEHOLDER_REGEX = Regex("""\{\{\w+\}\}""")
    }
}
