/// Lightweight service locator for kernel-scoped singletons (e.g. chat completion
/// connectors, embedding generators, memory stores).
///
/// Services are keyed by type name and an optional service ID to allow multiple
/// implementations to coexist (e.g. primary vs. fallback LLM connector).
///
/// - Note: `@unchecked Sendable` — callers must ensure registry mutations happen
///   before the kernel is shared across concurrency domains (i.e. setup only).
public final class ServiceRegistry: @unchecked Sendable {
    private struct Key: Hashable {
        let typeName: String
        let serviceId: String
    }

    private var store: [Key: Any] = [:]

    public init() {}

    public func register<T>(_ type: T.Type = T.self, instance: T, id: String = "") {
        store[Key(typeName: String(reflecting: type), serviceId: id)] = instance
    }

    public func getOrNil<T>(_ type: T.Type = T.self, id: String = "") -> T? {
        store[Key(typeName: String(reflecting: type), serviceId: id)] as? T
    }

    public func getRequired<T>(_ type: T.Type = T.self, id: String = "") throws -> T {
        guard let service = getOrNil(type, id: id) else {
            throw ServiceNotFoundError(type: type, id: id)
        }
        return service
    }

    public func getAll<T>(_ type: T.Type = T.self) -> [T] {
        store.values.compactMap { $0 as? T }
    }
}
