package io.github.bgaurav7.edgekernel

import io.github.bgaurav7.edgekernel.agents.ChatCompletionAgent
import io.github.bgaurav7.edgekernel.agents.GroupChat
import io.github.bgaurav7.edgekernel.agents.GroupChatMember
import io.github.bgaurav7.edgekernel.agents.GroupChatException
import io.github.bgaurav7.edgekernel.connectors.FinishReason
import io.github.bgaurav7.edgekernel.connectors.makeInferenceResult
import io.github.bgaurav7.edgekernel.testing.ScriptedChatConnector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupChatTest {
    private var open = 0
    private var maxOpen = 0

    private fun member(name: String) = GroupChatMember(name) {
        open++; maxOpen = maxOf(maxOpen, open)
        val kernel = Kernel.builder().withChatCompletion(ScriptedChatConnector(makeInferenceResult(text = "$name speaks"))).build()
        GroupChatMember.Seat(ChatCompletionAgent(kernel, name = name), close = { open-- })
    }

    private val members get() = listOf(member("A"), member("B"), member("C"))

    @Test
    fun `speakers rotate and the chat stops at the turn cap`() {
        val turns = GroupChat(members, maxTurns = 6).run("topic")

        assertEquals(listOf("A", "B", "C", "A", "B", "C"), turns.map { it.speaker })
        assertEquals(1, maxOpen)
        assertEquals(0, open)
    }

    @Test
    fun `a stop predicate ends the chat`() {
        val turns = GroupChat(members, maxTurns = 6, stopWhen = { it.index == 4 }).run("topic")

        assertEquals(4, turns.size)
    }

    @Test
    fun `cancel stops the chat after the active turn`() {
        lateinit var chat: GroupChat
        chat = GroupChat(members, maxTurns = 6)

        val turns = chat.run("topic") { if (it.index == 2) chat.cancel() }

        assertEquals(2, turns.size)
        assertTrue(open == 0)
    }

    @Test
    fun `later speakers see the earlier replies`() {
        var seenByB = ""
        val b = GroupChatMember("B") {
            val connector = ScriptedChatConnector(makeInferenceResult(text = "ok"))
            val agent = ChatCompletionAgent(Kernel.builder().withChatCompletion(connector).build())
            GroupChatMember.Seat(agent, close = { seenByB = agent.history.messages.first().parts.first().text.orEmpty() })
        }

        GroupChat(listOf(member("A"), b), maxTurns = 2).run("topic")

        assertTrue(seenByB, seenByB.contains("A: A speaks") && seenByB.contains("Reply as B."))
    }

    @Test
    fun `an empty reply with a runtime error note ends the chat with an error and closes the seat`() {
        val failing = GroupChatMember("A") {
            open++
            val connector = ScriptedChatConnector(makeInferenceResult(text = "", finishReason = FinishReason.OTHER, metadata = mapOf("error" to "boom")))
            GroupChatMember.Seat(ChatCompletionAgent(Kernel.builder().withChatCompletion(connector).build(), name = "A"), close = { open-- })
        }

        val e = runCatching { GroupChat(listOf(failing), maxTurns = 2).run("topic") }.exceptionOrNull()

        assertTrue(e is GroupChatException)
        assertEquals("A could not reply in turn 1: boom", e?.message)
        assertEquals(0, open)
    }
}
