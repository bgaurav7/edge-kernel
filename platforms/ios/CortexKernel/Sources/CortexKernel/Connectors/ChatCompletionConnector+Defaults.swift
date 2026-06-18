import CortexKernelCore

/// Default no-op implementations for connector methods not typically customized in tests or simple fakes.
///
/// Implement `runCompletion` and/or `runCompletionStreaming`; the other path is bridged in
/// ``ChatCompletionConnector+Extensions``.
public extension ChatCompletionConnector {
    func submitToolResult(
        result: ToolResult,
        settings: ExecutionSettings
    ) -> InferenceResult {
        makeInferenceResult(text: "")
    }

    func fetchModelId() -> String { "stub" }

    func fetchAttributes() -> [String: String] { [:] }

    func fetchModelInfo() -> ModelInfo {
        ModelInfo(modelId: fetchModelId(), attributes: fetchAttributes())
    }

    func cancel() {}
}
