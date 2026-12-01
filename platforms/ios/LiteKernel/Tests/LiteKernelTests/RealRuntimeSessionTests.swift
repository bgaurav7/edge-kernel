import LiteKernelCoreKit
import Testing
@testable import LiteKernel

@Suite("Real runtime sessions", .serialized)
struct RealRuntimeSessionTests {

    @Test("create and close a session on the real runtime")
    func createAndClose() {
        let runtime = LiteKernelRuntime.getRuntime()
        let baseline = runtime.getActiveSessionCount()

        let session = runtime.createSession(modelPath: "real-runtime-test", options: SessionOptions())
        #expect(runtime.getActiveSessionCount() == baseline + 1)
        #expect(session.metadata.isActive == true)

        session.close()
        #expect(runtime.getActiveSessionCount() == baseline)

        session.close()
        #expect(runtime.getActiveSessionCount() == baseline)
    }

    @Test("session.cancel() leaves the session open")
    func cancelLeavesOpen() {
        let runtime = LiteKernelRuntime.getRuntime()
        let baseline = runtime.getActiveSessionCount()

        let session = runtime.createSession(modelPath: "real-runtime-test", options: SessionOptions())
        #expect(runtime.getActiveSessionCount() == baseline + 1)

        session.cancel()
        #expect(session.metadata.isActive == true)
        #expect(runtime.getActiveSessionCount() == baseline + 1)

        session.close()
        #expect(runtime.getActiveSessionCount() == baseline)
    }

    @Test("cancelAgentScope keeps both sessions open")
    func cancelAgentScopeKeepsSessionsOpen() {
        let runtime = LiteKernelRuntime.getRuntime()
        let baseline = runtime.getActiveSessionCount()

        let first = runtime.createSession(
            modelPath: "real-runtime-test",
            options: SessionOptions(agentScopeTag: "a")
        )
        let second = runtime.createSession(
            modelPath: "real-runtime-test",
            options: SessionOptions(agentScopeTag: "b")
        )
        #expect(runtime.getActiveSessionCount() == baseline + 2)

        runtime.cancelAgentScope(scopeTag: "a")
        #expect(runtime.getActiveSessionCount() == baseline + 2)
        #expect(first.metadata.isActive == true)
        #expect(second.metadata.isActive == true)

        first.close()
        second.close()
        #expect(runtime.getActiveSessionCount() == baseline)
    }

    @Test("cancelAgentScope with an unknown tag does nothing")
    func cancelUnknownTagDoesNothing() {
        let runtime = LiteKernelRuntime.getRuntime()
        let baseline = runtime.getActiveSessionCount()

        let session = runtime.createSession(modelPath: "real-runtime-test", options: SessionOptions())
        #expect(runtime.getActiveSessionCount() == baseline + 1)

        runtime.cancelAgentScope(scopeTag: "no-such-scope-tag")
        #expect(runtime.getActiveSessionCount() == baseline + 1)
        #expect(session.metadata.isActive == true)

        session.close()
        #expect(runtime.getActiveSessionCount() == baseline)
    }

    @Test("withSession closes on return")
    func withSessionClosesOnReturn() {
        let runtime = LiteKernelRuntime.getRuntime()
        let baseline = runtime.getActiveSessionCount()

        let value = runtime.withSession(modelPath: "real-runtime-test") { _ in 42 }

        #expect(value == 42)
        #expect(runtime.getActiveSessionCount() == baseline)
    }
}
