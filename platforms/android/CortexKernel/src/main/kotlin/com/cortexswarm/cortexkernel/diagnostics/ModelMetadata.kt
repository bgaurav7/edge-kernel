package com.cortexswarm.cortexkernel.diagnostics

/**
 * Static connector and model descriptor surfaced through [AgentDiagnostics].
 *
 * Connectors populate this at registration time or during the first completion call.
 * Fields are informational; the SDK does not enforce any contract on their values.
 *
 * @param connectorId   Identifier for the connector implementation (e.g. "litert-lm").
 * @param modelId       Model identifier reported by the backend (e.g. "gemma-3-2b-it-q4").
 * @param modelFamily   High-level family label (e.g. "gemma", "llama").
 * @param backend       Execution backend label (e.g. "on-device", "cloud", "stub").
 * @param contextWindow Maximum context length in tokens; null if unreported.
 * @param modalities    Input/output modalities supported (e.g. ["text"], ["text", "image"]).
 */
data class ModelMetadata(
    val connectorId: String = "unknown",
    val modelId: String = "unknown",
    val modelFamily: String = "unknown",
    val backend: String = "unknown",
    val contextWindow: Int? = null,
    val modalities: List<String> = listOf("text"),
)
