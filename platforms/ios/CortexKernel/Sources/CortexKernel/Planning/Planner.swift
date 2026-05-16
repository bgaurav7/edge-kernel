import Foundation

/// Reserved for MVP+ planning strategies (sequential, step-wise, handlebars).
///
/// A planner decomposes a high-level goal into an ordered sequence of kernel
/// function calls executed by ``CortexKernel``.
public protocol Planner {
    // TODO(MVP+): func createPlan(goal: String, kernel: CortexKernel) async throws -> Plan
}
