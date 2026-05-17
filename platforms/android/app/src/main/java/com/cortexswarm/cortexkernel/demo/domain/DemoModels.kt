package com.cortexswarm.cortexkernel.demo.domain

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatRole
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ExecutionSettings
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolChoiceMode
import com.cortexswarm.cortexkernel.connectors.defaultExecutionSettings
import com.cortexswarm.cortexkernel.planning.ToolCallRecord
import java.util.UUID

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: ChatRole,
    val text: String,
    val isError: Boolean = false,
    val isStreaming: Boolean = false,
    val toolCalls: List<ToolCallRecord> = emptyList(),
    val thinkingContent: String? = null,
    val imageBytes: ByteArray? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as ChatMessage
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}

data class ExecutionPreferences(
    var isStreamingEnabled: Boolean = true,
    var maxToolIterations: Int = 10,
    var showThinking: Boolean = true,
    var showDiagnostics: Boolean = true,
    var toolChoiceMode: ToolChoiceMode = ToolChoiceMode.AUTO,
    var isJsonModeEnabled: Boolean = false,
    var executionSettings: ExecutionSettings = defaultExecutionSettings(),
)

data class PromptTemplateSummary(
    val id: String,
    val name: String,
    val variableNames: List<String>,
)

data class RenderedTemplatePreview(
    val text: String,
    val hasUnresolvedPlaceholders: Boolean,
)

data class TemplateVariable(
    val key: String,
    val value: String,
)

data class PluginSummary(
    val name: String,
    val description: String,
    val isEnabled: Boolean,
    val functions: List<FunctionSummary>,
)

data class FunctionSummary(
    val name: String,
    val description: String,
    val parameters: List<FunctionParameter>,
    val returnDescription: String? = null,
)

data class FunctionParameter(
    val name: String,
    val description: String,
    val isRequired: Boolean,
    val enumValues: List<String> = emptyList(),
)

data class FunctionInvocationRequest(
    val pluginName: String,
    val functionName: String,
    val arguments: Map<String, String>,
)

data class FunctionInvocationResult(
    val success: Boolean,
    val value: String?,
    val errorMessage: String?,
)
