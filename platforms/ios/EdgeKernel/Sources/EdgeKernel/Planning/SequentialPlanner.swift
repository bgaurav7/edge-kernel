@preconcurrency import EdgeKernelCoreKit
import Foundation

/// Asks the model for a plan as structured JSON (ordered tool steps), then runs the steps through
/// the same tool path as chat, so `FunctionFilter`s apply.
///
/// The model picks the tools, so `approve` is required: it is asked before each step, and a refused
/// step does not run and ends the plan.
///
/// A plan is checked as a whole before anything runs: valid JSON, at most `maxSteps` steps, every
/// tool registered. Running stops at the first error. No nested plans: a step is one tool call.
public final class SequentialPlanner: Planner, @unchecked Sendable {
    public static let defaultMaxSteps = 5

    public static let planSchema = #"{"type":"object","properties":{"steps":{"type":"array","items":{"type":"object","properties":{"tool":{"type":"string"},"arguments":{"type":"array","items":{"type":"object","properties":{"name":{"type":"string"},"value":{"type":"string"}},"required":["name","value"]}}},"required":["tool","arguments"]}}},"required":["steps"]}"#

    private let kernel: Kernel
    public let maxSteps: Int
    private let approve: @Sendable (PlanStep) -> Bool

    public init(kernel: Kernel, maxSteps: Int = SequentialPlanner.defaultMaxSteps, approve: @escaping @Sendable (PlanStep) -> Bool) {
        self.kernel = kernel
        self.maxSteps = maxSteps
        self.approve = approve
    }

    public func createPlan(goal: String) throws -> Plan {
        var settings = defaultExecutionSettings()
        settings.constrainedDecoding = CoreExtensions.schemaDecoding(Self.planSchema)
        // An empty registry: the model must answer with the plan, not call tools itself.
        let reply = try ChatCompletionAgent(kernel: kernel, name: "Planner", instructions: instructions())
            .invoke(userMessage: "Goal: \(goal)", options: AgentInvokeOptions(executionSettings: settings), plugins: PluginRegistry())
        if reply.text.isEmpty, let error = reply.result.metadata["error"] {
            throw PlanningError("The model could not make a plan: \(error)")
        }
        do { return try parsePlan(goal: goal, json: reply.text) }
        catch let e as PlanningError { throw PlanningError("\(e.message) Model said: \(reply.text.prefix(400))") }
    }

    /// Runs the steps in order through the function filters; stops after the first error.
    public func run(_ plan: Plan) throws -> PlanOutcome {
        try validate(plan) // a hand-built plan gets the same checks as a model's
        var results: [PlanStepResult] = []
        for (i, step) in plan.steps.enumerated() {
            let call = ToolCall(id: "plan-\(i + 1)", name: step.tool, arguments: step.arguments)
            let rawResult: FunctionResult = approve(step)
                ? try invokeToolWithFilters(call, plugins: kernel.plugins, filters: kernel.functionFilters)
                : .failure("not approved")
            let result: FunctionResult
            switch rawResult {
            case .success(let value): result = .success(truncateToolResult(value))
            case .failure(let message): result = .failure(truncateToolResult(message))
            }
            results.append(PlanStepResult(step: step, result: result))
            if case .failure = result { break }
        }
        return PlanOutcome(plan: plan, results: results)
    }

    public func createAndRun(goal: String) throws -> PlanOutcome {
        try run(try createPlan(goal: goal))
    }

    func parsePlan(goal: String, json: String) throws -> Plan {
        let steps: [PlanStep]
        do {
            guard let data = json.data(using: .utf8),
                  let root = try JSONSerialization.jsonObject(with: data) as? [String: Any],
                  let raw = root["steps"] as? [[String: Any]] else {
                throw PlanningError("The plan is not valid JSON in the expected shape.")
            }
            steps = try raw.map { step in
                guard let tool = step["tool"] as? String else {
                    throw PlanningError("A plan step has no tool.")
                }
                let pairs = (step["arguments"] as? [[String: Any]]) ?? []
                var args: [String: String] = [:]
                for pair in pairs {
                    guard let name = pair["name"] as? String else {
                        throw PlanningError("A plan argument needs a name and a value.")
                    }
                    args[name] = try planString(pair["value"])
                }
                return PlanStep(tool: tool, arguments: args)
            }
        } catch let error as PlanningError {
            throw error
        } catch {
            throw PlanningError("The plan is not valid JSON in the expected shape.")
        }
        let plan = Plan(goal: goal, steps: steps)
        try validate(plan)
        return plan
    }

    /// Checks the whole plan before any step runs.
    private func validate(_ plan: Plan) throws {
        let steps = plan.steps
        if steps.isEmpty { throw PlanningError("The plan has no steps.") }
        if steps.count > maxSteps { throw PlanningError("The plan has \(steps.count) steps; the limit is \(maxSteps).") }
        for step in steps {
            let (plugin, function) = parseToolName(step.tool)
            guard let meta = kernel.plugins.getFunction(pluginName: plugin, functionName: function)?.metadata else {
                throw PlanningError("The plan uses an unknown tool '\(step.tool)'.")
            }
            let known = Set(meta.parameters.map(\.name))
            if let extra = step.arguments.keys.first(where: { !known.contains($0) }) {
                throw PlanningError("'\(step.tool)' has no argument '\(extra)'.")
            }
            if let missing = meta.parameters.first(where: { $0.isRequired && step.arguments[$0.name] == nil }) {
                throw PlanningError("'\(step.tool)' needs the argument '\(missing.name)'.")
            }
        }
    }

    /// Argument values may be strings, numbers or booleans; all become strings the same way on
    /// both platforms (integer 5 -> "5", true -> "true"). Objects, arrays and null are rejected.
    private func planString(_ value: Any?) throws -> String {
        if let s = value as? String { return s }
        if let num = value as? NSNumber {
            if CFGetTypeID(num) == CFBooleanGetTypeID() { return num.boolValue ? "true" : "false" }
            let d = num.doubleValue
            if !d.isInfinite && d == d.rounded() && abs(d) < 9e15 { return String(Int64(d)) }
            return num.stringValue
        }
        throw PlanningError("A plan argument needs a name and a value.")
    }

    private func instructions() -> String {
        let tools = kernel.plugins.allFunctions.map { f in
            "- \(f.fullyQualifiedName)(\(f.parameters.map(\.name).joined(separator: ", "))): \(f.description)"
        }.joined(separator: "\n")
        return "Make a plan of at most \(maxSteps) steps to reach the goal. Use only these tools, " +
            "by their exact names. Give each tool's \"arguments\" as a list of name and value pairs (empty if none). " +
            "Example: {\"steps\":[{\"tool\":\"Plugin.name\",\"arguments\":[{\"name\":\"text\",\"value\":\"abc\"}]}]}\n\(tools)"
    }
}
