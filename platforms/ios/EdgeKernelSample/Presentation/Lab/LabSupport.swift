import EdgeKernel
import EdgeKernelCoreKit
import Foundation

/// Scoring inference runs off the main actor (`invoke` blocks for the whole reply), one question at a time across screens.
@globalActor actor LabInference { static let shared = LabInference() }

/// First reply text of one fresh agent: short, steady answers (temperature 0) for scoring screens.
@LabInference
func askOnce(
    _ kernel: Kernel, _ prompt: String, maxTokens: Int,
    prepare: @Sendable (ChatCompletionAgent) -> Void = { _ in }
) async throws -> String {
    let agent = ChatCompletionAgent(kernel: kernel)
    prepare(agent)
    let options = AgentInvokeOptions(executionSettings: makeExecutionSettings(temperature: 0, maxTokens: Int32(maxTokens)))
    return try await agent.invoke(userMessage: prompt, options: options).result.text
}
