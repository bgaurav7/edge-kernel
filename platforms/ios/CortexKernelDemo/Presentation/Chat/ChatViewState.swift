import CortexKernel
import CortexKernelCore

struct ChatViewState: Sendable {
    var messages: [ChatMessageViewData] = []
    var isLoading = false
    var error: String?
    var canSend = true
    var isStreamingEnabled = true
    var canStop = false
}
