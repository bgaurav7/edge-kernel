package io.github.bgaurav7.edgekernel.connectors

/**
 * Canonical source of truth for default [ExecutionSettings].
 */
object ExecutionSettingsDefaults {
    /**
     * Returns the default execution settings: deterministic (0.0 temperature),
     * backend-default token limit (0 maxTokens), and standard nucleus sampling (1.0 topP).
     */
    fun `default`(): ExecutionSettings = ExecutionSettings(
        temperature = 0.0f,
        maxTokens = 0,
        topP = 1.0f,
        stopSequences = emptyList(),
        candidateCount = 1,
        tools = emptyList()
    )
}
