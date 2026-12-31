import EdgeKernelCoreKit
import Testing
@testable import EdgeKernel

private final class Log: @unchecked Sendable {
    var ran: [String] = []
    var filtered: [String] = []
}

private func planner(_ log: Log, _ planJson: String, maxSteps: Int = 5, refused: Set<String> = []) throws -> SequentialPlanner {
    let plugin = Plugin(name: "Note", description: "Notes")
        .addFunction(KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(pluginName: "Note", name: "add", description: "Adds a note",
                                             parameters: [KernelParameterMetadata(name: "text", description: "The note", isRequired: true)]),
            handler: { args in log.ran.append("add:\(args["text"] ?? "")"); return .success("added") }
        ))
        .addFunction(KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(pluginName: "Note", name: "fail", description: "Always fails", parameters: []),
            handler: { _ in log.ran.append("fail"); return .failure("boom") }
        ))
    let kernel = try Kernel.builder()
        .withChatCompletion(ScriptedChatConnector(makeInferenceResult(text: planJson)))
        .withPlugin(plugin)
        .withFunctionFilter { call, next in log.filtered.append(call.name); return try next(call) }
        .build()
    return SequentialPlanner(kernel: kernel, maxSteps: maxSteps) { !refused.contains($0.tool) }
}

private func step(_ tool: String, _ text: String = "x") -> String {
    #"{"tool":"\#(tool)","arguments":[{"name":"text","value":"\#(text)"}]}"#
}

@Suite("Sequential planner")
struct SequentialPlannerTests {
    @Test("a refused step does not run and ends the plan")
    func refusedStep() throws {
        let log = Log()
        let p = try planner(log, #"{"steps":[\#(step("Note.add")),{"tool":"Note.fail"},\#(step("Note.add"))]}"#, refused: ["Note.fail"])
        let outcome = try p.createAndRun(goal: "g")
        #expect(log.ran == ["add:x"])
        #expect(log.filtered == ["Note.add"])
        #expect(outcome.failed)
    }


    @Test("a 3-step plan runs in order through the function filters")
    func runsInOrder() throws {
        let log = Log()
        let p = try planner(log, #"{"steps":[\#(step("Note.add", "1")),\#(step("Note.add", "2")),\#(step("Note.add", "3"))]}"#)

        let outcome = try p.createAndRun(goal: "write three notes")

        #expect(log.ran == ["add:1", "add:2", "add:3"])
        #expect(log.filtered == ["Note.add", "Note.add", "Note.add"])
        #expect(outcome.results.count == 3)
        #expect(!outcome.failed)
    }

    @Test("running stops at the first error")
    func stopsOnError() throws {
        let log = Log()
        let p = try planner(log, #"{"steps":[\#(step("Note.add")),{"tool":"Note.fail"},\#(step("Note.add"))]}"#)

        let outcome = try p.createAndRun(goal: "g")

        #expect(log.ran == ["add:x", "fail"])
        #expect(outcome.failed)
    }

    @Test("broken JSON, an unknown tool or too many steps run nothing")
    func badPlans() throws {
        let log = Log()
        let bad = [
            "not json",
            #"{"steps":[\#(step("Note.nope"))]}"#,
            #"{"steps":[\#(step("Note.add")),\#(step("Note.add"))]}"#,
            #"{"steps":[]}"#,
        ]
        for json in bad {
            let p = try planner(log, json, maxSteps: 1)
            #expect(throws: PlanningError.self) { try p.createAndRun(goal: "g") }
        }
        #expect(log.ran.isEmpty)
    }

    @Test("a later step with a missing or unknown argument stops the plan before any step runs")
    func badArguments() throws {
        let log = Log()
        let bad = [
            #"{"steps":[\#(step("Note.add")),{"tool":"Note.add"}]}"#,
            #"{"steps":[\#(step("Note.add")),{"tool":"Note.add","arguments":[{"name":"nope","value":"v"}]}]}"#,
            #"{"steps":[{"tool":"Note.add","arguments":[{"name":"text","value":[1]}]}]}"#,
            #"{"steps":[{"tool":"Note.add","arguments":[{"name":"text","value":{"v":1}}]}]}"#,
            #"{"steps":[{"tool":"Note.add","arguments":[{"name":"text","value":null}]}]}"#,
        ]
        for json in bad {
            let p = try planner(log, json)
            #expect(throws: PlanningError.self) { try p.createAndRun(goal: "g") }
        }
        #expect(log.ran.isEmpty)
    }

    @Test("number and boolean argument values become strings")
    func numberAndBooleanValues() throws {
        let log = Log()
        let p = try planner(log, #"{"steps":[{"tool":"Note.add","arguments":[{"name":"text","value":5}]}]}"#)
        _ = try p.createAndRun(goal: "g")
        #expect(log.ran == ["add:5"])

        log.ran = []
        let q = try planner(log, #"{"steps":[{"tool":"Note.add","arguments":[{"name":"text","value":true}]}]}"#)
        _ = try q.createAndRun(goal: "g")
        #expect(log.ran == ["add:true"])
    }

    @Test("a hand-built plan is checked before it runs")
    func handBuilt() throws {
        let log = Log()
        let p = try planner(log, #"{"steps":[]}"#, maxSteps: 2)

        #expect(throws: PlanningError.self) {
            try p.run(Plan(goal: "g", steps: Array(repeating: PlanStep(tool: "Note.add", arguments: ["text": "x"]), count: 3)))
        }
        #expect(throws: PlanningError.self) { try p.run(Plan(goal: "g", steps: [PlanStep(tool: "Note.nope")])) }
        #expect(log.ran.isEmpty)
    }
}
