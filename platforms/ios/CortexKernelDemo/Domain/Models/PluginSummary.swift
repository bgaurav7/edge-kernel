import Foundation

struct PluginSummary: Equatable, Identifiable {
    var id: String { name }
    let name: String
    let description: String
    let isEnabled: Bool
    let functions: [FunctionSummary]
}
