package io.github.bgaurav7.edgekernel.planning

import io.github.bgaurav7.edgekernel.plugins.FunctionResult

/** One tool call in a [Plan]: the fully qualified tool name (`Plugin.function`) and its arguments. */
data class PlanStep(val tool: String, val arguments: Map<String, String> = emptyMap())

/** An ordered list of tool calls that reach [goal]. */
data class Plan(val goal: String, val steps: List<PlanStep>)

/** The plan could not be made or is not allowed. Nothing ran. */
class PlanningException(message: String) : Exception(message)

data class PlanStepResult(val step: PlanStep, val result: FunctionResult)

/** [results] has one entry per step that ran; it stops at the first error. */
data class PlanOutcome(val plan: Plan, val results: List<PlanStepResult>) {
    val failed: Boolean get() = results.lastOrNull()?.result is FunctionResult.Error
}

/** Turns a goal into a [Plan]. Running it is separate: see [SequentialPlanner.run]. */
interface Planner {
    /** @throws PlanningException when the model gives no valid plan. */
    fun createPlan(goal: String): Plan
}
