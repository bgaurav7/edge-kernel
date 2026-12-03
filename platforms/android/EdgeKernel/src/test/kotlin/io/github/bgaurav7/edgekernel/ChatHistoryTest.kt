package io.github.bgaurav7.edgekernel

import io.github.bgaurav7.edgekernel.connectors.*
import io.github.bgaurav7.edgekernel.history.ChatHistory
import java.util.Base64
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
        assertEquals(ChatRole.SYSTEM, history.messages[0].role)
        assertEquals(ChatRole.USER, history.messages[1].role)
        assertEquals(ChatRole.ASSISTANT, history.messages[2].role)
    }

    @Test
    fun `message content is preserved`() {
        val history = ChatHistory()
        history.addUserMessage("ping")
        assertEquals("ping", history.messages[0].textContent)
    }

    @Test
    fun `addToolResultMessage stores result in ToolResult`() {
        val history = ChatHistory()
        history.addToolResultMessage("tc-1", "Weather.getForecast", "Sunny, 30°C")

        val msg = history.messages[0]
        assertEquals(ChatRole.TOOL, msg.role)
        assertEquals("tc-1", msg.toolCallId)
        assertEquals(1, msg.toolResults.size)
        assertEquals("Sunny, 30°C", msg.toolResults[0].result)
        assertEquals("Weather.getForecast", msg.toolResults[0].name)
        assertEquals(false, msg.toolResults[0].isError)
    }

    @Test
    fun `addAssistantWithToolCallsMessage encodes tool calls in metadata`() {
        val history = ChatHistory()
        val toolCall = ToolCall(
            "c1", "Calc.add", mapOf("a" to "2", "b" to "3"),
        )
        history.addAssistantWithToolCallsMessage(listOf(toolCall))

        val msg = history.messages[0]
        assertEquals(ChatRole.ASSISTANT, msg.role)
        assertTrue(msg.metadata.containsKey(MetadataKeys.TOOL_CALLS))
        val encoded = msg.metadata[MetadataKeys.TOOL_CALLS] ?: ""
        assertTrue(encoded.contains("\"id\":\"c1\""))
        assertTrue(encoded.contains("\"name\":\"Calc.add\""))
    }

    @Test
    fun `clear removes all messages`() {
        val history = ChatHistory()
        history.addUserMessage("hello")
        history.clear()
        assertTrue(history.messages.isEmpty())
    }

    @Test
    fun `addUserImage stores base64 data and mime type`() {
        val history = ChatHistory()
        val bytes = byteArrayOf(1, 2, 3)
        history.addUserImage(bytes, "image/png")

        val msg = history.messages[0]
        assertEquals(ChatRole.USER, msg.role)
        val part = msg.parts[0]
        assertEquals(ContentPartType.IMAGE, part.type)
        assertEquals(Base64.getEncoder().encodeToString(bytes), part.data)
        assertEquals("image/png", part.mimeType)
    }

    @Test
    fun `addUserAudio stores base64 data and mime type`() {
        val history = ChatHistory()
        val bytes = byteArrayOf(1, 2, 3)
        history.addUserAudio(bytes)

        val msg = history.messages[0]
        val part = msg.parts[0]
        assertEquals(ContentPartType.AUDIO, part.type)
        assertEquals(Base64.getEncoder().encodeToString(bytes), part.data)
        assertEquals("audio/wav", part.mimeType)
    }
}
