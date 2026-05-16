package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.history.AuthorRole
import com.cortexswarm.cortexkernel.history.ChatHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatHistoryTest {

    @Test
    fun `starts empty`() {
        assertTrue(ChatHistory().messages.isEmpty())
    }

    @Test
    fun `appends messages in insertion order`() {
        val history = ChatHistory()
        history.addSystemMessage("sys")
        history.addUserMessage("hello")
        history.addAssistantMessage("hi")
        assertEquals(3, history.messages.size)
        assertEquals(AuthorRole.System, history.messages[0].role)
        assertEquals(AuthorRole.User, history.messages[1].role)
        assertEquals(AuthorRole.Assistant, history.messages[2].role)
    }

    @Test
    fun `message content is preserved`() {
        val history = ChatHistory()
        history.addUserMessage("ping")
        assertEquals("ping", history.messages[0].content)
    }
}
