import EdgeKernelCoreKit
import Testing
@testable import EdgeKernel

private final class Runs: @unchecked Sendable {
    var arguments: [[String: String]] = []
    var seen: [String] = []
}

private func agent(_ runs: Runs, _ filters: [FunctionFilter], finishReason: FinishReason = .stop) throws -> ChatCompletionAgent {
    let connector = ScriptedChatConnector(
        makeInferenceResult(finishReason: finishReason, toolCalls: [ToolCall(id: "c1", name: "Mail.send", arguments: ["to": "a"])]),
        makeInferenceResult(text: "done")
    )
    let plugin = Plugin(name: "Mail", description: "Mail")
        .addFunction(KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(pluginName: "Mail", name: "send", description: "Sends mail", parameters: []),
            handler: { args in
                runs.arguments.append(args)
                return .success("sent")
            }
        ))
    var builder = Kernel.builder().withChatCompletion(connector)
    builder = try builder.withPlugin(plugin)
    for filter in filters { builder = builder.withFunctionFilter(filter) }
    return ChatCompletionAgent(kernel: try builder.build())
}

private struct Crash: Error {}

@Suite("Function filters")
struct FunctionFilterTests {

    @Test("a filter that does not call next blocks the function")
    func blocks() throws {
        let runs = Runs()
        let response = try agent(runs, [{ _, _ in .failure("not approved") }]).invoke(userMessage: "send it")

        #expect(runs.arguments.isEmpty)
        #expect(response.toolCallLog.first?.result == "Error: not approved")
        #expect(response.text == "done")
    }

    @Test("a filter that throws blocks the function")
    func throwing() throws {
        let runs = Runs()
        let response = try agent(runs, [{ _, _ in throw Crash() }]).invoke(userMessage: "send it")

        #expect(runs.arguments.isEmpty)
        #expect(response.toolCallLog.first?.result.hasPrefix("Error: ") == true)
    }

    @Test("filters run in registration order around the function")
    func order() throws {
        let runs = Runs()
        func named(_ name: String) -> FunctionFilter {
            { call, next in
                runs.seen.append("\(name) before")
                let result = try next(call)
                runs.seen.append("\(name) after")
                return result
            }
        }
        let response = try agent(runs, [named("first"), named("second")]).invoke(userMessage: "send it")

        #expect(runs.seen == ["first before", "second before", "second after", "first after"])
        #expect(response.toolCallLog.first?.result == "sent")
        #expect(runs.arguments.count == 1)
    }

    @Test("a filter can change the arguments and the result")
    func rewrite() throws {
        let runs = Runs()
        let response = try agent(runs, [{ call, next in
            _ = try next(ToolCall(id: call.id, name: call.name, arguments: ["to": "b"]))
            return .success("redacted")
        }]).invoke(userMessage: "send it")

        #expect(runs.arguments == [["to": "b"]])
        #expect(response.toolCallLog.first?.result == "redacted")
    }

    @Test("a filter that is cancelled stops the invoke")
    func cancelled() throws {
        let runs = Runs()
        let cancelling = try agent(runs, [{ _, _ in throw CancellationError() }])

        #expect(throws: CancellationError.self) { try cancelling.invoke(userMessage: "send it") }
        #expect(runs.arguments.isEmpty)
    }

    @Test("filters also guard streaming")
    func streaming() async throws {
        let runs = Runs()
        let guarded = try agent(runs, [{ _, _ in .failure("not approved") }], finishReason: .toolCall)

        for try await _ in try guarded.invokeStreaming(userMessage: "send it") {}

        #expect(runs.arguments.isEmpty)
        #expect(guarded.history.messages.contains { $0.toolResults.contains { $0.result.contains("not approved") } })
    }
}
