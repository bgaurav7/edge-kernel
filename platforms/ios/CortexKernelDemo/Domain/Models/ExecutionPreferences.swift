import Foundation
import CortexKernel

struct ExecutionPreferences: Sendable {
    var isStreamingEnabled: Bool = true
    var maxToolIterations: Int = 10
    var showThinking: Bool = true
    var showDiagnostics: Bool = true
    var executionSettings: ExecutionSettings = makeExecutionSettings()
}
