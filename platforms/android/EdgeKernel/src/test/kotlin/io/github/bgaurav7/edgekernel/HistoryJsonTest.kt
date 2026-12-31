package io.github.bgaurav7.edgekernel

import io.github.bgaurav7.edgekernel.connectors.*
import io.github.bgaurav7.edgekernel.history.ChatHistory
import io.github.bgaurav7.edgekernel.history.HistoryFormatException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryJsonTest {

    private fun full(): ChatHistory = ChatHistory().apply {
        addSystemMessage("be brief \"quoted\"\nline")
        addUserMessage("weather in Paris?")
        addAssistantWithToolCallsMessage(
            listOf(ToolCall("c1", "weather", mapOf("city" to "Paris"))),
            content = "checking",
        )
        addToolResultMessage("c1", "weather", "sunny, 21°C", isError = false)
        addToolResultMessage("c2", "weather", "boom", isError = true)
        addAssistantMessage("It is sunny. ☀")
    }

    private fun shape(h: ChatHistory) = h.messages.map { m ->
        listOf(
            m.role, m.name, m.toolCallId, m.metadata,
            m.parts.map { Triple(it.type, it.text, it.mimeType) },
            m.toolResults.map { listOf(it.callId, it.name, it.result, it.isError) },
        )
    }

    @Test
    fun `round trip keeps system user assistant tool call and tool result messages`() {
        val original = full()
        val restored = ChatHistory.fromJson(original.toJson(), trustSystem = true)
        assertEquals(shape(original), shape(restored))
    }

    @Test
    fun `a restored file cannot bring its own system message unless trusted`() {
        val json = full().toJson()

        assertTrue(ChatHistory.fromJson(json).messages.none { it.role == ChatRole.SYSTEM })
    }

    @Test
    fun `empty history round trips`() {
        assertTrue(ChatHistory.fromJson(ChatHistory().toJson()).messages.isEmpty())
    }

    @Test
    fun `broken json fails and a new version fails`() {
        for (bad in listOf("", "not json", "{", """{"version":2,"messages":[]}""", """{"messages":[]}""",
            """{"version":1}""", """{"version":1,"messages":[{"role":"NOPE","parts":[]}]}""")) {
            assertThrows("accepted: $bad", HistoryFormatException::class.java) { ChatHistory.fromJson(bad) }
        }
    }

    @Test
    fun `images and audio are left out and marked`() {
        val h = ChatHistory().apply {
            addUserMessage("look")
            addUserImage(byteArrayOf(1, 2, 3), "image/png")
            addUserAudio(byteArrayOf(4, 5), "audio/wav")
        }
        val json = h.toJson()
        assertTrue("no pixel data in the file", !json.contains("AQID"))
        val r = ChatHistory.fromJson(json).messages
        assertEquals(3, r.size)
        assertEquals(ContentPartType.TEXT, r[1].parts.single().type)
        assertEquals("[image omitted]", r[1].parts.single().text)
        assertEquals("[audio omitted]", r[2].parts.single().text)
    }

    @Test
    fun `a failed decode leaves an existing history unchanged`() {
        val h = full()
        val before = shape(h)
        assertThrows(HistoryFormatException::class.java) { ChatHistory.fromJson("{") }
        assertEquals(before, shape(h))
    }
}
