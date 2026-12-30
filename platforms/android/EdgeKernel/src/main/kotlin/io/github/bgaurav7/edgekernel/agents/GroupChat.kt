package io.github.bgaurav7.edgekernel.agents

/** A speaker's turn failed in the runtime (the reply was empty and carried an error note). */
class GroupChatException(val speaker: String, val turn: Int, val note: String, val transcript: List<GroupChatTurn>) :
    Exception("$speaker could not reply in turn $turn: $note")

/** One reply in a [GroupChat]: who spoke ([speaker]), in which turn (from 1), and what. */
data class GroupChatTurn(val index: Int, val speaker: String, val text: String)

/**
 * One agent's seat in a [GroupChat]. [open] is called when it is the agent's turn and must give
 * an agent whose connector is ready (for example a new `AgentThread`); [close] is called when
 * the turn ends, so only one runtime session is open at a time. [cancel] stops the open turn.
 */
class GroupChatMember(
    val name: String,
    val open: () -> Seat,
) {
    class Seat(
        val agent: ChatCompletionAgent,
        val cancel: () -> Unit = {},
        val close: () -> Unit = {},
    )
}

/**
 * Agents take turns, round-robin, on one shared transcript. Each turn the speaker is shown the
 * transcript so far and replies as itself. The chat ends after [maxTurns], when [stopWhen] is
 * true for a turn, or on [cancel]. Not thread-safe except [cancel].
 */
class GroupChat(
    private val members: List<GroupChatMember>,
    val maxTurns: Int,
    private val stopWhen: (GroupChatTurn) -> Boolean = { false },
) {
    init {
        require(members.isNotEmpty()) { "A group chat needs at least one member." }
        require(maxTurns > 0) { "maxTurns must be positive." }
    }

    @Volatile private var cancelled = false
    @Volatile private var cancelActive: () -> Unit = {}

    fun cancel() {
        cancelled = true
        cancelActive()
    }

    /** Runs the chat; [onTurn] is called after each reply. Returns the transcript. */
    fun run(topic: String, onTurn: (GroupChatTurn) -> Unit = {}): List<GroupChatTurn> {
        cancelled = false
        val transcript = mutableListOf<GroupChatTurn>()
        for (turn in 1..maxTurns) {
            if (cancelled) break
            val member = members[(turn - 1) % members.size]
            val seat = member.open()
            val reply = try {
                cancelActive = seat.cancel
                if (cancelled) break
                val r = seat.agent.invoke(prompt(member.name, topic, transcript))
                // The runtime reports a failed generation as an empty reply with an error note, not as a throw.
                val note = r.result.metadata["error"]
                if (r.text.isEmpty() && note != null) throw GroupChatException(member.name, turn, note, transcript.toList())
                r.text
            } finally {
                cancelActive = {}
                seat.close()
            }
            val spoken = GroupChatTurn(turn, member.name, reply)
            transcript += spoken
            onTurn(spoken)
            if (stopWhen(spoken)) break
        }
        return transcript
    }

    private fun prompt(name: String, topic: String, transcript: List<GroupChatTurn>): String =
        buildString {
            append("Topic: ").append(topic).append('\n')
            transcript.forEach { append(it.speaker).append(": ").append(it.text).append('\n') }
            append("Reply as ").append(name).append('.')
        }
}
