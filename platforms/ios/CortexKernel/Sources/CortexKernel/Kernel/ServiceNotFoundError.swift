/// Thrown by ``ServiceRegistry/getRequired(_:id:)`` when no service matches
/// the requested type and id combination.
public struct ServiceNotFoundError: Error, CustomStringConvertible {
    public let type: Any.Type
    public let id: String

    public var description: String {
        var msg = "Service not found: \(type)"
        if !id.isEmpty { msg += " (id='\(id)')" }
        msg += ". Ensure the service is registered with KernelBuilder before calling build()."
        return msg
    }
}
