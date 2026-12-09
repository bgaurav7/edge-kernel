import EdgeKernel
import Foundation
import Testing
@testable import SampleKit

private final class FakeSession: InferenceSession, @unchecked Sendable {
    var cancels = 0
    var closes = 0
    var id: String { "s" }
    var metadata: SessionMetadata { fatalError("not used") }
    func cancel() { cancels += 1 }
    func close() { closes += 1 }
}

private final class FakeRuntime: InferenceRuntime, @unchecked Sendable {
    var sessions: [FakeSession] = []
    var isInitialized: Bool { true }
    var diagnostics: RuntimeDiagnostics { fatalError("not used") }
    func createSession(modelPath: String, options: SessionOptions) -> InferenceSession {
        let session = FakeSession()
        sessions.append(session)
        return session
    }
    func cancelAgentScope(scopeTag: String) {}
    func getActiveSessionCount() -> Int32 { Int32(sessions.filter { $0.closes == 0 }.count) }
}

@Suite struct ChatThreadsTests {
    private func threads(_ runtime: FakeRuntime) throws -> ChatThreads {
        try ChatThreads {
            ChatThread(
                thread: AgentThread(runtime: runtime, modelPath: "model"),
                kernel: try Kernel.builder().build(allowMissingChatCompletion: true)
            )
        }
    }

    @Test func startsOnOneThread() throws {
        let runtime = FakeRuntime()
        _ = try threads(runtime)
        #expect(runtime.sessions.count == 1)
    }

    @Test func stopCancelsOnlyThisChatsSessionAndLeavesItOpen() throws {
        let runtime = FakeRuntime()
        let chats = try threads(runtime)
        chats.cancel()
        #expect(runtime.sessions[0].cancels == 1)
        #expect(runtime.sessions[0].closes == 0)
        withExtendedLifetime(chats) {}
    }

    @Test func newConversationClosesTheOldThreadAndStartsACleanOne() throws {
        let runtime = FakeRuntime()
        let chats = try threads(runtime)
        let old = chats.current
        old.thread.history.addUserMessage("hello")

        let fresh = try chats.startNew()

        #expect(runtime.sessions[0].closes == 1)
        #expect(runtime.sessions.count == 2)
        #expect(fresh.thread !== old.thread)
        #expect(fresh.thread.history.messages.isEmpty)
        #expect(runtime.getActiveSessionCount() == 1)
    }

    @Test func failedNewThreadLeavesTheCurrentOneOpenAndUsable() throws {
        let runtime = FakeRuntime()
        var calls = 0
        let chats = try ChatThreads {
            calls += 1
            if calls == 2 { throw FactoryError() }
            return ChatThread(
                thread: AgentThread(runtime: runtime, modelPath: "model"),
                kernel: try Kernel.builder().build(allowMissingChatCompletion: true)
            )
        }
        let before = chats.current

        #expect(throws: FactoryError.self) { try chats.startNew() }

        #expect(chats.current.thread === before.thread)
        #expect(runtime.sessions[0].closes == 0)
        chats.cancel()
        #expect(runtime.sessions[0].cancels == 1)
    }
}

private struct FactoryError: Error {}
