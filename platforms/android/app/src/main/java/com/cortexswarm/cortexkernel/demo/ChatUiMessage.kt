package com.cortexswarm.cortexkernel.demo

import com.cortexswarm.cortexkernel.history.AuthorRole

/** UI model for a single message bubble in the chat transcript. */
data class ChatUiMessage(
    val role: AuthorRole,
    val text: String,
    val isError: Boolean = false,
)
