import EdgeKernelCoreKit
import Testing
@testable import EdgeKernel

private struct Crash: Error {}

private func agent(_ connector: ScriptedChatConnector, _ filters: [InvokeFilter]) throws -> ChatCompletionAgent {
    var builder = Kernel.builder().withChatCompletion(connector)
    for filter in filters { builder = builder.withInvokeFilter(filter) }
    return ChatCompletionAgent(kernel: try builder.build())
}

private final class Seen: @unchecked Sendable { var lines: [String] = [] }

@Suite("Invoke filters")
struct InvokeFilterTests {
    @Test("streaming refuses a kernel with invoke filters")
    func streamingRefused() throws {
        let a = try agent(ScriptedChatConnector(makeInferenceResult(text: "x")), [{ _, _ in blockedResponse("no") }])
        #expect(throws: StreamingNotFilteredError.self) { _ = try a.invokeStreaming(userMessage: "hi") }
        #expect(a.history.messages.isEmpty)
    }


    @Test("a filter can rewrite the prompt the model sees")
    func rewrites() throws {
        let connector = ScriptedChatConnector(makeInferenceResult(text: "model answer"))
        let a = try agent(connector, [{ ctx, next in
            var changed = ctx
            changed.prompt = "[safe] " + ctx.prompt
            return try next(changed)
        }])

        _ = try a.invoke(userMessage: "hello")

        #expect(a.history.messages.last { $0.role == .user }?.parts.first?.text == "[safe] hello")
    }

    @Test("a filter that does not call next blocks the model and the history")
    func blocks() throws {
        let connector = ScriptedChatConnector(makeInferenceResult(text: "model answer"))
        let a = try agent(connector, [{ _, _ in blockedResponse("not allowed") }])

        let response = try a.invoke(userMessage: "hello")

        #expect(response.text == "not allowed")
        #expect(connector.callCount == 0)
        #expect(a.history.messages.isEmpty)
    }

    @Test("a filter that throws stops the invoke before the model")
    func throwing() throws {
        let connector = ScriptedChatConnector(makeInferenceResult(text: "model answer"))
        let a = try agent(connector, [{ _, _ in throw Crash() }])

        #expect(throws: Crash.self) { try a.invoke(userMessage: "hello") }
        #expect(connector.callCount == 0)
    }

    @Test("calling next a second time in one filter throws")
    func doubleNext() throws {
        let connector = ScriptedChatConnector(makeInferenceResult(text: "model answer"))
        let a = try agent(connector, [{ ctx, next in _ = try next(ctx); return try next(ctx) }])

        #expect(throws: InvokeFilterUsageError.self) { try a.invoke(userMessage: "hello") }
    }

    @Test("the first filter is the outermost and sees the final answer")
    func order() throws {
        let seen = Seen()
        func named(_ n: String) -> InvokeFilter {
            { ctx, next in
                seen.lines.append("\(n) before")
                defer { seen.lines.append("\(n) after") }
                return try next(ctx)
            }
        }
        let a = try agent(ScriptedChatConnector(makeInferenceResult(text: "model answer")), [named("a"), named("b")])

        let response = try a.invoke(userMessage: "hi")

        #expect(seen.lines == ["a before", "b before", "b after", "a after"])
        #expect(response.text == "model answer")
    }
}
