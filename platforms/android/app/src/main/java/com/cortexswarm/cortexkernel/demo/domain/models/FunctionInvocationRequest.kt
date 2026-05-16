package com.cortexswarm.cortexkernel.demo.domain.models

data class FunctionInvocationRequest(
    val pluginName: String,
    val functionName: String,
    val arguments: Map<String, String>,
)
