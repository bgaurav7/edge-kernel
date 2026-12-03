package io.github.bgaurav7.edgekernel.kernel

/**
 * Lightweight service locator for kernel-scoped singletons (e.g. chat completion
 * connectors, embedding generators, memory stores).
 *
 * Services are keyed by type and an optional service ID to allow multiple
 * implementations to coexist (e.g. primary vs. fallback LLM connector).
 */
class ServiceRegistry {
    @Suppress("UNCHECKED_CAST")
    private val services = mutableMapOf<ServiceKey<*>, Any>()

    fun <T : Any> register(type: Class<T>, instance: T, id: String = "") {
        services[ServiceKey(type, id)] = instance
    }

    inline fun <reified T : Any> register(instance: T, id: String = "") =
        register(T::class.java, instance, id)

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> getOrNull(type: Class<T>, id: String = ""): T? =
        services[ServiceKey(type, id)] as T?

    inline fun <reified T : Any> getOrNull(id: String = ""): T? =
        getOrNull(T::class.java, id)

    fun <T : Any> getRequired(type: Class<T>, id: String = ""): T =
        getOrNull(type, id) ?: throw ServiceNotFoundException(type, id)

    inline fun <reified T : Any> getRequired(id: String = ""): T =
        getRequired(T::class.java, id)

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> getAll(type: Class<T>): List<T> =
        services.entries
            .filter { (key, _) -> key.type == type }
            .map { (_, v) -> v as T }

    inline fun <reified T : Any> getAll(): List<T> = getAll(T::class.java)
}
