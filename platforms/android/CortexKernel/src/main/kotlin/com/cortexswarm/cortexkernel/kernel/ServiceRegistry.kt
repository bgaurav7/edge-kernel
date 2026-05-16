package com.cortexswarm.cortexkernel.kernel

/**
 * Lightweight service locator for kernel-scoped singletons (e.g. chat completion
 * connectors, embedding generators, memory stores).
 *
 * Services are keyed by type and an optional service ID to allow multiple
 * implementations to coexist (e.g. primary vs. fallback LLM connector).
 */
class ServiceRegistry {
    private val services = mutableMapOf<String, Any>()

    // TODO(MVP): register<T>(), get<T>(), getAll<T>() with type-safe accessors
}
