package com.cortexswarm.cortexkernel.demo.domain.models

data class FunctionInvocationResult(
    val success: Boolean,
    val value: String?,
    val errorMessage: String?,
)
