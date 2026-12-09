package io.github.bgaurav7.edgekernel.lab

import org.json.JSONArray

/** One multiple-choice question. [answer] is the letter of the right choice. */
data class Question(val id: String, val subject: String, val question: String, val choices: List<String>, val answer: Char)

object Mmlu {
    fun parse(json: String): List<Question> {
        val array = JSONArray(json)
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            val choices = o.getJSONArray("choices")
            Question(
                id = o.getString("id"),
                subject = o.getString("subject"),
                question = o.getString("question"),
                choices = (0 until choices.length()).map { choices.getString(it) },
                answer = o.getString("answer").single(),
            )
        }
    }

    fun prompt(q: Question): String = buildString {
        append(q.question).append('\n')
        q.choices.forEachIndexed { i, c -> append('A' + i).append(". ").append(c).append('\n') }
        append("Answer with only the letter of the correct choice.")
    }

    // shortcut: the first standalone capital A to D wins; "A" starting a sentence can fool it. Upgrade if replies get wordy.
    private val letter = Regex("(?<![A-Za-z])([A-D])(?![A-Za-z])")

    /** The letter the reply chose, or null when it names none (that counts as wrong). */
    fun extractLetter(reply: String): Char? = letter.find(reply)?.groupValues?.get(1)?.single()
}

data class Answer(val question: Question, val reply: String, val predicted: Char?) {
    val correct: Boolean get() = predicted == question.answer
}

/** Score of an MMLU run. [total] is how many questions were planned; the run may stop early. */
data class AccuracyResult(val answers: List<Answer>, val total: Int, val elapsedMs: Double, val timedOut: Boolean) {
    val correct: Int get() = answers.count { it.correct }
    val answered: Int get() = answers.size

    /** Right answers over questions asked so far; 0 when none were asked. */
    val accuracy: Double get() = if (answers.isEmpty()) 0.0 else correct.toDouble() / answers.size

    /** Per subject: right and asked. */
    val bySubject: Map<String, Pair<Int, Int>>
        get() = answers.groupBy { it.question.subject }.mapValues { (_, a) -> a.count { it.correct } to a.size }
}
