package com.msusman.droidforce.ui

import java.util.Locale

/** Creates a stable, readable title from the first user message without invoking the model. */
fun conversationTitleFrom(message: String): String {
    val words = message.trim().replace(Regex("\\s+"), " ")
        .split(' ')
        .map { it.trim { char -> !char.isLetterOrDigit() && char !in "'’-" } }
        .filter(String::isNotBlank)
        .take(6)
    if (words.isEmpty()) return "New Chat"
    val title = words.joinToString(" ") { word ->
        word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
    }
    return if (title.length <= 40) title else title.take(37).trimEnd() + "…"
}
