package com.cortexswarm.cortexkernel.demo.domain.models

data class FunctionSummary(
    val name: String,
    val description: String,
    val parameters: List<FunctionParameter>,
    val returnDescription: String? = null,
)
