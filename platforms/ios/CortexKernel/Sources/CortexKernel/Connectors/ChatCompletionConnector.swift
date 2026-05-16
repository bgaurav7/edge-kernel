import Foundation

/// Contract for on-device (or remote) chat-completion backends.
///
/// The primary implementation lives in `CortexKernelCore` and wraps the
/// LiteRT-LM / LimeIDL C++ layer via Gluecodium-generated Swift bindings.
/// This protocol keeps `CortexKernel` free of native dependencies at the API boundary.
public protocol ChatCompletionConnector: AnyObject {
    // TODO(MVP): func getChatMessageContents(history: ChatHistory, settings: PromptExecutionSettings) async throws -> [ChatMessageContent]
    // TODO(MVP): func streamingChatMessageContents(history: ChatHistory, settings: PromptExecutionSettings) -> AsyncThrowingStream<StreamingChatMessageContent, Error>
}
