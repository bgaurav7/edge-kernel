import Foundation

struct FunctionInvocationResult: Equatable {
    let success: Bool
    let value: String?
    let errorMessage: String?
}
