import EdgeKernelCoreKit
import Testing
@testable import EdgeKernel

private final class FakeSession: InferenceSession, @unchecked Sendable {
    private(set) var closes = 0
    var id: String { "fake" }
    var metadata: SessionMetadata { fatalError("not used") }
    func cancel() {}
    func close() { closes += 1 }
}

private final class FakeRuntime: InferenceRuntime, @unchecked Sendable {
    private(set) var sessions: [FakeSession] = []
    private(set) var modelPaths: [String] = []
    private(set) var options: [SessionOptions] = []

    var isInitialized: Bool { true }
    var diagnostics: any RuntimeDiagnostics { fatalError("not used") }
    func createSession(modelPath: String, options: SessionOptions) -> any InferenceSession {
        modelPaths.append(modelPath)
        self.options.append(options)
        let session = FakeSession()
        sessions.append(session)
        return session
    }
    func cancelAgentScope(scopeTag: String) {}
    func getActiveSessionCount() -> Int32 { 0 }
}

private struct BodyFailed: Error {}

@Suite("Runtime sessions")
struct RuntimeSessionTests {

    @Test("withSession closes the session when the block returns, even if the handle escapes")
    func closesOnReturn() {
        let runtime = FakeRuntime()
        var kept: SessionHandle?

        let value = runtime.withSession(modelPath: "model") { handle in
            kept = handle
            return 7
        }

        #expect(value == 7)
        #expect(kept != nil)
        #expect(runtime.sessions.first?.closes == 1)
    }

    @Test("withSession closes the session when the block throws")
    func closesOnThrow() {
        let runtime = FakeRuntime()
        var kept: SessionHandle?

        #expect(throws: BodyFailed.self) {
            try runtime.withSession(modelPath: "model") { handle in
                kept = handle
                throw BodyFailed()
            }
        }

        #expect(kept != nil)
        #expect(runtime.sessions.first?.closes == 1)
    }

    @Test("createSession without options asks for an interactive session")
    func defaultOptions() {
        let runtime = FakeRuntime()

        _ = runtime.createSession(modelPath: "model")

        #expect(runtime.modelPaths == ["model"])
        #expect(runtime.options.first?.priority == .interactive)
        #expect(runtime.options.first?.backgroundExecution == false)
    }

    @Test("a released SessionHandle closes its session")
    func releaseCloses() {
        let session = FakeSession()

        do { _ = SessionHandle(session) }

        #expect(session.closes == 1)
    }

    @Test("withSession passes every option field to createSession")
    func optionPassthrough() throws {
        let runtime = FakeRuntime()
        let options = SessionOptions(
            priority: .background,
            tag: "t",
            backgroundExecution: true,
            agentScopeTag: "a"
        )

        let value = runtime.withSession(modelPath: "m", options: options) { _ in 9 }

        #expect(value == 9)
        #expect(runtime.modelPaths == ["m"])
        let captured = try #require(runtime.options.first)
        #expect(captured.priority == .background)
        #expect(captured.tag == "t")
        #expect(captured.backgroundExecution == true)
        #expect(captured.agentScopeTag == "a")
        #expect(runtime.sessions.first?.closes == 1)
    }

    @Test("SessionHandle.close() twice then release closes the fake session exactly once")
    func doubleCloseIsIdempotent() {
        let session = FakeSession()

        do {
            let handle = SessionHandle(session)
            handle.close()
            handle.close()
        }

        #expect(session.closes == 1)
    }
}
