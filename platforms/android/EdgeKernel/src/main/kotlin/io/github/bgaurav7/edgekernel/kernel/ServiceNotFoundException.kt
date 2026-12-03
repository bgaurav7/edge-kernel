package io.github.bgaurav7.edgekernel.kernel

/**
 * Thrown by [ServiceRegistry.getRequired] when no service matches the requested
 * type + id combination.
 */
class ServiceNotFoundException(type: Class<*>, id: String = "") : Exception(
    buildString {
        append("Service not found: ${type.simpleName}")
        if (id.isNotEmpty()) append(" (id='$id')")
        append(". Ensure the service is registered with KernelBuilder before calling build().")
    }
)
