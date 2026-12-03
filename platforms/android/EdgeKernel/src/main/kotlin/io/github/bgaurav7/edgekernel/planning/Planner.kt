package io.github.bgaurav7.edgekernel.planning

/**
 * Reserved for MVP+ planning strategies (sequential, step-wise, handlebars).
 *
 * A planner decomposes a high-level goal into an ordered sequence of kernel
 * function calls that are executed by [io.github.bgaurav7.edgekernel.Kernel].
 */
interface Planner {
    // TODO(MVP+): createPlan(goal: String, kernel: Kernel): Plan
}
