package com.cortexswarm.cortexkernel.demo.domain.models

data class FunctionParameter(
    val name: String,
    val description: String,
    val isRequired: Boolean,
    val enumValues: List<String> = emptyList(),
)
