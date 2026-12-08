import EdgeKernelCoreKit
import Testing
@testable import EdgeKernel

// Uses the real runtime: creating a session does not load the model. These count the
// runtime's open sessions, so they share the serialized suite that does the same.
extension RealRuntimeSessionTests {

    @Test("a thread opens one session and close closes it once")
    func openAndClose() {
        let runtime = EdgeKernelRuntime.getRuntime()
        let baseline = runtime.getActiveSessionCount()

        let thread = AgentThread(runtime: runtime, modelPath: "agent-thread-test")
        #expect(runtime.getActiveSessionCount() == baseline + 1)

        thread.cancel()
        #expect(thread.session.metadata.isActive == true)

        thread.close()
        thread.close()
        #expect(runtime.getActiveSessionCount() == baseline)
    }

    @Test("releasing a thread closes its session")
    func releaseCloses() {
        let runtime = EdgeKernelRuntime.getRuntime()
        let baseline = runtime.getActiveSessionCount()
        do {
            let thread = AgentThread(runtime: runtime, modelPath: "agent-thread-test")
            #expect(thread.session.metadata.isActive == true)
        }
        #expect(runtime.getActiveSessionCount() == baseline)
    }

    @Test("threads have their own id and history, and an agent uses the one given")
    func history() {
        let runtime = EdgeKernelRuntime.getRuntime()
        let first = AgentThread(runtime: runtime, modelPath: "agent-thread-test")
        let second = AgentThread(runtime: runtime, modelPath: "agent-thread-test")

        first.history.addUserMessage("hi")

        #expect(first.id != second.id)
        #expect(second.history.messages.isEmpty)
        let agent = ChatCompletionAgent(kernel: Kernel(services: ServiceRegistry(), plugins: PluginRegistry()), history: first.history)
        #expect(agent.history === first.history)
    }
}
