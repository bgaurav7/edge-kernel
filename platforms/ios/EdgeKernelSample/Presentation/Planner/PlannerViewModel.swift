import EdgeKernel
import EdgeKernelCoreKit
import Foundation
import Observation

private nonisolated final class CallCounter: @unchecked Sendable {
    private let lock = NSLock()
    private var count = 0
    func add() { lock.lock(); count += 1; lock.unlock() }
    func take() -> Int { lock.lock(); defer { lock.unlock() }; let n = count; count = 0; return n }
}

@MainActor
@Observable
final class PlannerViewModel {
    var goal = "Reverse the word \"edge\", then count the words in \"edge kernel on device\"."
    private(set) var output = ""
    private(set) var running = false

    private let kernel: Kernel
    private let seen = CallCounter()

    init(connector: any ChatCompletionConnector) throws {
        let seen = seen
        // The function filter sees every planned step, the same as it sees a tool call in chat.
        kernel = try Kernel.builder()
            .withChatCompletion(connector)
            .withPlugin(EchoPlugin.plugin)
            .withFunctionFilter { call, next in seen.add(); return try next(call) }
            .build()
    }

    // Every step is approved: the only tools are the demo ones, which just transform text.
    func run() {
        let goal = goal.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !goal.isEmpty, !running else { return }
        running = true
        output = ""
        let kernel = kernel
        let seen = seen
        DispatchQueue.global(qos: .userInitiated).async {
            let text: String
            do {
                let outcome = try SequentialPlanner(kernel: kernel) { _ in true }.createAndRun(goal: goal)
                let plan = outcome.plan.steps.enumerated().map { "\($0.offset + 1). \($0.element.tool) \($0.element.arguments)" }
                let results = outcome.results.map { r -> String in
                    switch r.result {
                    case .success(let v): return "\(r.step.tool) → \(v)"
                    case .failure(let m): return "\(r.step.tool) → Error: \(m)"
                    }
                }
                text = "Plan\n\(plan.joined(separator: "\n"))\n\nResults\n\(results.joined(separator: "\n"))\n\n"
                    + "Function filter saw \(seen.take()) call(s)." + (outcome.failed ? "\nStopped at the first error." : "\nDone.")
            } catch let error as PlanningError {
                text = "No plan: \(error.message)"
            } catch {
                text = "Error: \(error.localizedDescription)"
            }
            Task { @MainActor in
                self.output = text
                self.running = false
            }
        }
    }
}
