package com.cortexswarm.cortexkernel.connectors

import com.cortexswarm.cortexkernel.history.ChatHistory

/**
 * Contract for on-device (or remote) chat-completion backends.
 *
 * The primary implementation lives in `cortexkernel-core` and wraps the
 * LiteRT-LM / LimeIDL C++ layer. This interface keeps `cortexkernel` free of
 * native dependencies at the API boundary.
 */
interface ChatCompletionConnector {
    // TODO(MVP): getChatMessageContents(history: ChatHistory, settings: PromptExecutionSettings): List<ChatMessageContent>
    // TODO(MVP): streamingChatMessageContents(history: ChatHistory, settings: PromptExecutionSettings): Flow<StreamingChatMessageContent>
}
