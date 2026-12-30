package com.ann.ebookreader.translate

/** Prepares selected text for the translator. */
object TranslationText {

    /** A few pages; more takes long and is read better as a book. */
    const val MAX_LENGTH = 5000

    private val spaces = Regex("[\\s\\u00A0]+")
    private val invisible = Regex("[\\u00AD\\u200B\\uFEFF]")

    /** The selection as plain text on one line per paragraph, or null when it has nothing to translate. */
    fun prepare(selected: String): String? {
        val text = selected.replace(invisible, "").lines()
            .map { it.replace(spaces, " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
        if (text.none(Char::isLetterOrDigit)) return null
        if (text.length <= MAX_LENGTH) return text
        // Ends at a whole word. Languages written without spaces have none nearby and are simply cut.
        val end = text.lastIndexOfAny(charArrayOf(' ', '\n'), MAX_LENGTH)
        return text.take(if (end > MAX_LENGTH - 200) end else MAX_LENGTH)
    }

    /** Everything is translated into Vietnamese, and Vietnamese into English. */
    fun target(source: String) = if (source == "vi") "en" else "vi"
}
