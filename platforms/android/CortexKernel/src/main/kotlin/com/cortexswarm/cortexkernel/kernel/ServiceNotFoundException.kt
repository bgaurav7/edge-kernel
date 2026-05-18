package com.cortexswarm.cortexkernel.kernel

/**
 * Thrown by [ServiceRegistry.getRequired] when no service matches the requested
 * type + id combination.
 */
class ServiceNotFoundException(type: Class<*>, id: String = "") : Exception(
    buildString {
        append("Service not found: ${type.simpleName}")
        if (id.isNotEmpty()) append(" (id='$id')")
        append(". Register with KernelBuilder.withChatCompletion(...) before build().")
    }
)
