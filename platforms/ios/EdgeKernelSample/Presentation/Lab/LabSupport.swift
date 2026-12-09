import EdgeKernel
import EdgeKernelCoreKit
import Foundation

/// First reply text of one fresh agent: short, steady answers (temperature 0) for scoring screens.
@MainActor
func askOnce(_ kernel: Kernel, _ prompt: String, maxTokens: Int, prepare: (ChatCompletionAgent) -> Void = { _ in }) async throws -> String {
    let agent = ChatCompletionAgent(kernel: kernel)
    prepare(agent)
    let options = AgentInvokeOptions(executionSettings: makeExecutionSettings(temperature: 0, maxTokens: Int32(maxTokens)))
    return try await agent.invoke(userMessage: prompt, options: options).result.text
}
