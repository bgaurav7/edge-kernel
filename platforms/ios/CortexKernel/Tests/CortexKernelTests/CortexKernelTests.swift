import Testing
@testable import CortexKernel

// TODO(MVP): add unit tests for CortexKernel, ChatHistory, KernelPromptTemplate, etc.

@Suite("CortexKernel Smoke Tests")
struct CortexKernelTests {
    @Test("Kernel builder produces a valid kernel")
    func kernelBuilderSmoke() {
        let kernel = Kernel()
        _ = kernel.plugins
        _ = kernel.services
    }

    @Test("ChatHistory appends messages in order")
    func chatHistoryOrder() {
        let history = ChatHistory()
        history.addSystemMessage("You are helpful.")
        history.addUserMessage("Hello!")
        #expect(history.messages.count == 2)
        #expect(history.messages[0].role == .system)
        #expect(history.messages[1].role == .user)
    }
}
