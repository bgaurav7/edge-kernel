package io.github.bgaurav7.litekernel.kernel

/**
 * Type-safe key for a service in [ServiceRegistry].
 *
 * Services with the same [type] but different [id]s coexist (e.g. primary vs
 * fallback connector). The default [id] is empty string.
 */
data class ServiceKey<T : Any>(
    val type: Class<T>,
    val id: String = "",
)
