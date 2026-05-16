import Foundation

struct FunctionInvocationRequest {
    let pluginName: String
    let functionName: String
    let arguments: [String: String]
}
