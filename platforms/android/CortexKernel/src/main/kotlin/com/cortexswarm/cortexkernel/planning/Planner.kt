package com.cortexswarm.cortexkernel.planning

/**
 * Reserved for MVP+ planning strategies (sequential, step-wise, handlebars).
 *
 * A planner decomposes a high-level goal into an ordered sequence of kernel
 * function calls that are executed by [com.cortexswarm.cortexkernel.kernel.CortexKernel].
 */
interface Planner {
    // TODO(MVP+): createPlan(goal: String, kernel: CortexKernel): Plan
}
