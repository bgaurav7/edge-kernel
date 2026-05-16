package com.cortexswarm.cortexkernel.demo.data.repository

internal object ResponseParser {
    private val thinkingRegex = Regex("""\[\[thinking\]\](.*?)\[\[/thinking\]\]""", RegexOption.DOT_MATCHES_ALL)

    fun extractThinking(text: String): Pair<String, String?> {
        val match = thinkingRegex.find(text) ?: return text to null
        val thinking = match.groupValues[1].trim()
        val visible = text.replace(thinkingRegex, "").trim()
        return visible to thinking.ifBlank { null }
    }

    fun estimateTokens(text: String): Int = (text.length / 4).coerceAtLeast(1)
}
