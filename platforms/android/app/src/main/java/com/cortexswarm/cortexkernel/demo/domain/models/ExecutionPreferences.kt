package com.cortexswarm.cortexkernel.demo.domain.models

data class ExecutionPreferences(
    val isStreamingEnabled: Boolean = true,
    val maxToolIterations: Int = 10,
    val showThinking: Boolean = true,
    val showDiagnostics: Boolean = true,
)
