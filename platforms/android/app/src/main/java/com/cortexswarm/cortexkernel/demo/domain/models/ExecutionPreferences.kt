package com.cortexswarm.cortexkernel.demo.domain.models

import com.cortexswarm.com.cortexswarm.cortexkernel.core.ExecutionSettings
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolChoiceMode
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings as ExecutionSettingsFactory

data class ExecutionPreferences(
    var isStreamingEnabled: Boolean = true,
    var maxToolIterations: Int = 10,
    var showThinking: Boolean = true,
    var showDiagnostics: Boolean = true,
    var toolChoiceMode: ToolChoiceMode = ToolChoiceMode.AUTO,
    var isJsonModeEnabled: Boolean = false,
    var executionSettings: ExecutionSettings = ExecutionSettingsFactory()
)
