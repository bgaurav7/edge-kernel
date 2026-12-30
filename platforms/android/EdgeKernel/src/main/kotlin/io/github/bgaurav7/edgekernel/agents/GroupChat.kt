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

    private val lock = Any()
    private var cancelled = false
    private var cancelActive: () -> Unit = {}

    fun cancel() {
        val active = synchronized(lock) {
            cancelled = true
            cancelActive
        }
        active()
    }

    /** Runs the chat; [onTurn] is called after each reply. Returns the transcript. */
    fun run(topic: String, onTurn: (GroupChatTurn) -> Unit = {}): List<GroupChatTurn> {
        synchronized(lock) { cancelled = false }
        val transcript = mutableListOf<GroupChatTurn>()
        for (turn in 1..maxTurns) {
            if (synchronized(lock) { cancelled }) break
            val member = members[(turn - 1) % members.size]
            val seat = member.open()
            val reply = try {
                synchronized(lock) { cancelActive = seat.cancel }
                if (synchronized(lock) { cancelled }) break
                val r = seat.agent.invoke(prompt(member.name, topic, transcript))
                // The runtime reports a failed generation as an empty reply with an error note, not as a throw.
                val note = r.result.metadata["error"]
                if (r.text.isEmpty() && note != null) throw GroupChatException(member.name, turn, note, transcript.toList())
                r.text
            } finally {
                synchronized(lock) { cancelActive = {} }
                seat.close()
            }
            val spoken = GroupChatTurn(turn, member.name, reply)
            transcript += spoken
            onTurn(spoken)
            if (stopWhen(spoken)) break
        }
        return transcript
    }

    // The prompt shows the topic and at most the last 12 turns. Newlines inside a speaker
    // name or reply are indented, so a turn cannot forge a new "Name:" line.
    private fun prompt(name: String, topic: String, transcript: List<GroupChatTurn>): String =
        buildString {
            append("Topic: ").append(topic).append('\n')
            transcript.takeLast(MAX_TURNS_IN_PROMPT).forEach {
                append(sanitize(it.speaker)).append(": ").append(sanitize(it.text)).append('\n')
            }
            append("Reply as ").append(name).append('.')
        }

    private fun sanitize(value: String): String =
        value.replace("\r\n", "\n").replace('\r', '\n').replace("\n", "\n  ")

    companion object {
        const val MAX_TURNS_IN_PROMPT = 12
    }
}
