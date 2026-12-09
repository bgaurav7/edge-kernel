package io.github.bgaurav7.edgekernel.sample.data.repository

internal object ChatResponseParsing {
    private val bracketThinkingRegex =
        Regex("""\[\[thinking\]\](.*?)\[\[/thinking\]\]""", RegexOption.DOT_MATCHES_ALL)
    private val xmlThinkingRegex =
        Regex("""<thinking>(.*?)</thinking>""", RegexOption.DOT_MATCHES_ALL)

    fun extractThinking(text: String): Pair<String, String?> {
        bracketThinkingRegex.find(text)?.let { match ->
            val thinking = match.groupValues[1].trim()
            val visible = text.replace(bracketThinkingRegex, "").trim()
            return visible to thinking.ifBlank { null }
        }
        xmlThinkingRegex.find(text)?.let { match ->
            val thinking = match.groupValues[1].trim()
            val visible = text.replace(xmlThinkingRegex, "").trim()
            return visible to thinking.ifBlank { null }
        }
        return text to null
    }

    fun estimateTokens(text: String): Int = (text.length / 4).coerceAtLeast(1)
}
