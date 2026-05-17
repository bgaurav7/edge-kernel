import CortexKernel
import CortexKernelCore
import Foundation

/// Simulated connector for demo builds.
///
/// Uses `CortexKernelCore` types (`ChatMessage`, `InferenceResult`, `StreamChunk`) directly.
/// Conformance to `ChatCompletionConnector` is declared in `StubConnector+ChatCompletion.swift`
/// to avoid ambiguity with `CortexKernelCore.ChatCompletionConnector`.
nonisolated final class StubConnector: @unchecked Sendable {
    static let modelId = "stub-v1"
    static let connectorName = "StubConnector (demo)"
    static let modelName = "CortexKernel Stub"
    static let modelFamily = "stub-sim"
    static let backend = "on-device-simulated"
    static let contextWindow = 8192
    private static let wordDelayNs: UInt64 = 60_000_000

    private let replies = [
        "Hello! I'm a stub connector. Connect a real LiteRT-LM model to enable on-device AI.",
        "CortexKernel Phase 1 is complete! Core types are now the canonical AI contract layer.",
        "Multi-turn history is active — I remember our previous messages within this session.",
        "This is a simulated streaming response. Plug in a real connector for live inference.",
        "The kernel, service registry, agent, and streaming layer are all wired up correctly.",
    ]
    private var replyIndex = 0

    func runCompletion(messages: [ChatMessage], settings: ExecutionSettings) throws -> InferenceResult {
        let lastUser = latestUserText(messages)
        if shouldRequestTool(messages: messages, settings: settings) {
            return makeInferenceResult(
                toolCalls: [
                    ToolCall(
                        id: "tc-\(UUID().uuidString)",
                        name: "Echo.echo",
                        arguments: ["text": lastUser.isEmpty ? "hello" : lastUser]
                    ),
                ]
            )
        }
        return makeInferenceResult(text: buildPlainReply(userText: lastUser, messages: messages))
    }

    func runCompletionStreaming(
        messages: [ChatMessage],
        settings: ExecutionSettings
    ) -> AsyncThrowingStream<StreamChunk, Error> {
        let emitsToolOnly = shouldRequestTool(messages: messages, settings: settings)
        let reply = buildPlainReply(userText: latestUserText(messages), messages: messages)
        let words = reply.components(separatedBy: " ")
        let delay = Self.wordDelayNs

        return AsyncThrowingStream { continuation in
            Task {
                if emitsToolOnly {
                    continuation.yield(
                        StreamChunk(text: "", index: 0, finishReason: .toolCall, metadata: [:])
                    )
                    continuation.finish()
                    return
                }
                var index: Int32 = 0
                for (i, word) in words.enumerated() {
                    let delta = i == 0 ? word : " \(word)"
                    continuation.yield(StreamChunk(text: delta, index: index, metadata: [:]))
                    index += 1
                    try await Task.sleep(nanoseconds: delay)
                }
                continuation.yield(
                    StreamChunk(text: "", index: index, finishReason: .stop, metadata: [:])
                )
                continuation.finish()
            }
        }
    }

    func fetchModelInfo() -> CortexKernelCore.ModelInfo {
        CortexKernelCore.ModelInfo(
            modelId: Self.modelId,
            displayName: Self.modelName,
            attributes: [
                "connector": Self.connectorName,
                "family": Self.modelFamily,
                "backend": Self.backend,
                "context_length": "\(Self.contextWindow)",
            ]
        )
    }

    // MARK: - Private helpers

    private func buildPlainReply(userText: String, messages: [ChatMessage]) -> String {
        let toolResult = messages.last(where: { $0.role == .tool })?.toolResults.first?.result
        if let echo = toolResult {
            return "[[thinking]]Model requested Echo.echo; composing final answer from tool output.[[/thinking]] Tool result applied. Echo returned: \"\(echo)\""
        }
        let base = userText.lowercased().contains("thinking")
            ? "[[thinking]]The user asked for reasoning visibility. Summarizing the stub reply.[[/thinking]] "
            : ""
        let reply = replies[replyIndex % replies.count]
        replyIndex += 1
        return base + reply
    }

    private func shouldRequestTool(messages: [ChatMessage], settings: ExecutionSettings) -> Bool {
        guard !settings.tools.isEmpty else { return false }
        guard let lastUserIdx = messages.lastIndex(where: { $0.role == .user }) else { return false }
        let afterUser = messages.suffix(from: messages.index(after: lastUserIdx))
        if afterUser.contains(where: { $0.role == .tool }) { return false }
        let userText = messages[lastUserIdx].textContent.lowercased()
        return userText.contains("tool") || userText.contains("echo") || userText.contains("invoke")
    }

    private func latestUserText(_ messages: [ChatMessage]) -> String {
        messages.last(where: { $0.role == .user })?.textContent ?? ""
    }
}
