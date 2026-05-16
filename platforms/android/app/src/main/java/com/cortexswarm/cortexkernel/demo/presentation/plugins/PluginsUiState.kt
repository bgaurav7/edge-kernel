package com.cortexswarm.cortexkernel.demo.presentation.plugins

import com.cortexswarm.cortexkernel.plugins.FunctionResult
import com.cortexswarm.cortexkernel.plugins.Plugin

data class PluginsUiState(
    val plugins: List<Plugin> = emptyList(),
    /** Currently selected plugin.function for invocation, or null. */
    val selectedPluginName: String? = null,
    val selectedFunctionName: String? = null,
    /** Current argument values for the selected function, keyed by parameter name. */
    val argumentValues: Map<String, String> = emptyMap(),
    /** Result of the most recent invocation, or null if none yet. */
    val lastResult: FunctionResult? = null,
    /** Fully-qualified name of the last invoked function. */
    val lastInvoked: String? = null,
)
