package com.msusman.droidforce.ui

import java.util.Locale

/** Creates a stable, readable title from the first user message without invoking the model. */
fun conversationTitleFrom(message: String): String {
    val rawWords = message.trim().replace(Regex("\\s+"), " ")
        .split(' ')
        .map { it.trim { char -> !char.isLetterOrDigit() && char !in "'’-" } }
        .filter(String::isNotBlank)
    val words = removeRepeatedWords(rawWords).take(6)
    if (words.isEmpty()) return "New Chat"
    val title = words.joinToString(" ") { word ->
        word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
    }
    return if (title.length <= 40) title else title.take(37).trimEnd() + "…"
}

private fun removeRepeatedWords(words: List<String>): List<String> {
    if (words.size < 6) return words
    for (period in 2..words.size / 3) {
        if (words.size % period != 0 || words.size / period < 3) continue
        val phrase = words.take(period).map { it.lowercase(Locale.ROOT) }
        if (words.chunked(period).all { chunk -> chunk.map { it.lowercase(Locale.ROOT) } == phrase }) {
            return words.take(period)
        }
    }
    return words
}
