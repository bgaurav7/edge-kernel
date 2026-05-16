import Foundation

struct FunctionSummary: Equatable, Identifiable {
    var id: String { name }
    let name: String
    let description: String
    let parameters: [FunctionParameter]
}
