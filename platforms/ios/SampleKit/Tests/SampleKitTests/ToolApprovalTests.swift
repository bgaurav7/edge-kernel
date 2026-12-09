import EdgeKernel
import Foundation
import Testing
@testable import SampleKit

private final class Run: @unchecked Sendable {
    private let lock = NSLock()
    private var _count = 0
    private var _result: FunctionResult?
    let done = DispatchSemaphore(value: 0)

    var count: Int { lock.withLock { _count } }
    var result: FunctionResult? { lock.withLock { _result } }

    /// Runs the filter off the test thread, as the app does, because it blocks until answered.
    func start(_ approval: ToolApproval) {
        let filter = approval.filter
        // A thread of its own: a blocked pool thread can starve the other tests on a small runner.
        Thread.detachNewThread { [self] in
            let call = ToolCall(id: "1", name: "Echo-reverse", arguments: ["text": "edge"])
            let result = try? filter(call) { _ in
                lock.withLock { _count += 1 }
                return .success("ran")
            }
            lock.withLock { _result = result }
            done.signal()
        }
    }

    func wait() -> Bool { done.wait(timeout: .now() + 5) == .success }
}

private func awaitRequest(_ approval: ToolApproval) throws -> ToolRequest {
    for _ in 0..<2000 {
        if let request = approval.pending { return request }
        Thread.sleep(forTimeInterval: 0.01)
    }
    return try #require(approval.pending)
}

private func isDeclined(_ result: FunctionResult?) -> Bool {
    if case .failure(let message)? = result { return message == ToolApproval.declined }
    return false
}

@Suite struct ToolApprovalTests {
    @Test func allowedCallRunsOnceAndShowsWhatWillRun() throws {
        let approval = ToolApproval()
        let run = Run()
        run.start(approval)
        let request = try awaitRequest(approval)
        #expect(request.name == "Echo-reverse")
        #expect(request.arguments == ["text": "edge"])
        #expect(run.count == 0)
        approval.answer(request.id, allow: true)
        #expect(run.wait())
        #expect(run.count == 1)
        #expect(approval.pending == nil)
    }

    @Test func declinedCallDoesNotRunAndReturnsTheRefusal() throws {
        let approval = ToolApproval()
        let run = Run()
        run.start(approval)
        approval.answer(try awaitRequest(approval).id, allow: false)
        #expect(run.wait())
        #expect(isDeclined(run.result))
        #expect(run.count == 0)
    }

    @Test func answerForAnEarlierRequestDoesNotApproveTheNextOne() throws {
        let approval = ToolApproval()
        let first = Run()
        first.start(approval)
        let stale = try awaitRequest(approval).id
        approval.answer(stale, allow: false)
        #expect(first.wait())

        let second = Run()
        second.start(approval)
        let request = try awaitRequest(approval)
        approval.answer(stale, allow: true)
        Thread.sleep(forTimeInterval: 0.1)
        #expect(second.count == 0)
        approval.answer(request.id, allow: false)
        #expect(second.wait())
        #expect(second.count == 0)
    }

    @Test func closeDeclinesTheWaitingCallAndEveryLaterOne() throws {
        let approval = ToolApproval()
        let waiting = Run()
        waiting.start(approval)
        _ = try awaitRequest(approval)
        approval.close()
        #expect(waiting.wait())
        #expect(isDeclined(waiting.result))

        let later = Run()
        later.start(approval)
        #expect(later.wait())
        #expect(isDeclined(later.result))
        #expect(waiting.count + later.count == 0)
    }
}
