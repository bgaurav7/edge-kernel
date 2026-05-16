package com.cortexswarm.cortexkernel.demo.domain.models

data class ModelInfo(
    val connectorName: String,
    val modelId: String,
    val turnCount: Int,
    val modelName: String = modelId,
    val modelFamily: String = "stub",
    val backend: String = "on-device-simulated",
    val contextWindow: Int = 8192,
    val supportedModalities: List<String> = listOf("text"),
)
