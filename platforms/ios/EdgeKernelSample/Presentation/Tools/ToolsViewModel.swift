import EdgeKernel
import EdgeKernelCoreKit
import Foundation
import Observation
import SampleKit

@MainActor
@Observable
final class ToolsViewModel {
    var prompt = "Use your tool to reverse the word \"edge\"."
    private(set) var output = ""
    private(set) var running = false
    private(set) var request: ToolRequest?

    private let kernel: Kernel
    private let approval = ToolApproval()

    init(connector: any ChatCompletionConnector) throws {
        kernel = try Kernel.builder()
            .withChatCompletion(connector)
            .withPlugin(EchoPlugin.plugin)
            .withFunctionFilter(approval.filter)
            .build()
        // Main queue, not Task: it keeps "cleared" ahead of the next request.
        approval.onChange { [weak self] request in
            DispatchQueue.main.async {
                MainActor.assumeIsolated { self?.request = request }
            }
        }
    }

    func answer(_ id: Int, allow: Bool) {
        request = nil
        approval.answer(id, allow: allow)
    }

    func run() {
        let prompt = prompt.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !prompt.isEmpty, !running else { return }
        running = true
        output = ""
        let kernel = kernel
        // Not a Task: the approval filter blocks its thread until the user answers.
        DispatchQueue.global(qos: .userInitiated).async {
            let text: String
            do {
                // A new agent each time: this screen shows one request, not a conversation.
                let response = try ChatCompletionAgent(kernel: kernel).invoke(userMessage: prompt)
                let log = response.toolCallLog.map { "\($0.call.name) → \($0.result)\n" }.joined()
                text = log + response.result.text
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
