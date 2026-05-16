import Foundation

/// Lightweight service locator for kernel-scoped singletons (e.g. chat completion
/// connectors, embedding generators, memory stores).
///
/// Services are keyed by type and an optional service ID to allow multiple
/// implementations to coexist (e.g. primary vs. fallback LLM connector).
public final class ServiceRegistry {
    private var services: [ObjectIdentifier: Any] = [:]

    public init() {}

    // TODO(MVP): register<T>(_:id:), get<T>(id:), getAll<T>() with type-safe accessors
}
