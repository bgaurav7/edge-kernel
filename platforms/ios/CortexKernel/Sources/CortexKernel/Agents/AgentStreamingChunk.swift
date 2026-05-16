/// A single incremental token chunk emitted during a streaming completion.
///
/// Collect chunks from ``ChatCompletionAgent/invokeStreaming(_:options:)`` and
/// append ``textDelta`` to your UI buffer. The final chunk has ``isFinal == true``
/// and carries the ``modelId``.
public struct AgentStreamingChunk: Sendable {
    /// Partial text fragment for this chunk. Empty on the final sentinel.
    public let textDelta: String

    /// `true` on the last chunk; signals end of the stream.
    public let isFinal: Bool

    /// Connector-reported model identifier, present on the final chunk.
    public let modelId: String?

    public init(textDelta: String, isFinal: Bool = false, modelId: String? = nil) {
        self.textDelta = textDelta
        self.isFinal = isFinal
        self.modelId = modelId
    }
}
