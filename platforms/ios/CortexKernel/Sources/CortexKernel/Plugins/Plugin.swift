import Foundation

/// Marker protocol for CortexKernel plugin types.
///
/// Conforming types expose ``KernelFunction``-tagged methods that are
/// auto-discovered by ``PluginRegistry`` at registration time.
public protocol KernelPlugin: AnyObject {
    /// Short name used to identify this plugin and namespace its functions.
    var pluginName: String { get }
}

public extension KernelPlugin {
    /// Defaults to the bare class name, mirroring Semantic Kernel behaviour.
    var pluginName: String { String(describing: type(of: self)) }
}
