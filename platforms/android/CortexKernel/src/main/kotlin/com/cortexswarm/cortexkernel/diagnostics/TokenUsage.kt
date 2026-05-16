package com.cortexswarm.cortexkernel.diagnostics

/**
 * Token consumption reported by the connector for a single completion turn or an entire
 * agent invocation.
 *
 * Connectors that cannot report usage may leave all counts at zero.
 *
 * @param promptTokens     Tokens consumed by the input prompt (including history).
 * @param completionTokens Tokens generated in the model output.
 * @param totalTokens      Sum of [promptTokens] + [completionTokens].
 */
data class TokenUsage(
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val totalTokens: Int = promptTokens + completionTokens,
) {
    operator fun plus(other: TokenUsage): TokenUsage = TokenUsage(
        promptTokens = this.promptTokens + other.promptTokens,
        completionTokens = this.completionTokens + other.completionTokens,
    )
}
