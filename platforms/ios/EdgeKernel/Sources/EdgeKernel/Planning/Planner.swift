import Foundation

/// One tool call in a `Plan`: the fully qualified tool name (`Plugin.function`) and its arguments.
public struct PlanStep: Equatable, Sendable {
    public let tool: String
    public let arguments: [String: String]

    public init(tool: String, arguments: [String: String] = [:]) {
        self.tool = tool
        self.arguments = arguments
    }
}

/// An ordered list of tool calls that reach `goal`.
public struct Plan: Equatable, Sendable {
    public let goal: String
    public let steps: [PlanStep]
}

/// The plan could not be made or is not allowed. Nothing ran.
public struct PlanningError: Error, LocalizedError, Equatable {
    public let message: String
    public init(_ message: String) { self.message = message }
    public var errorDescription: String? { message }
}

public struct PlanStepResult {
    public let step: PlanStep
    public let result: FunctionResult
}

/// `results` has one entry per step that ran; it stops at the first error.
public struct PlanOutcome {
    public let plan: Plan
    public let results: [PlanStepResult]

    public var failed: Bool {
        if case .failure? = results.last?.result { return true }
        return false
    }
}

/// Turns a goal into a `Plan`. Running it is separate: see `SequentialPlanner.run`.
public protocol Planner {
    /// Throws `PlanningError` when the model gives no valid plan.
    func createPlan(goal: String) throws -> Plan
}
