package com.ann.ebookreader.book

import java.util.Locale

/** What the file of a text book tells about it, besides title and author. What it does not say is null or empty. */
data class BookAbout(
    val series: String? = null,
    /** As written in the file, such as "3" or "2.5". */
    val volume: String? = null,
    val publisher: String? = null,
    val year: Int? = null,
    val language: Locale? = null,
    val subjects: List<String> = emptyList(),
    /** Paragraphs, without any markup. */
    val description: String? = null,
) {
    companion object {
        private val BREAK = Regex("(?i)<br\\s*/?>|</(p|div|li|h[1-6])>")
        private val TAG = Regex("<[^>]*>")
        private val ENTITY = Regex("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);")
        private val YEAR = Regex("(?<!\\d)(1[0-9]{3}|20[0-9]{2})(?!\\d)")
        private val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ")

        /** Descriptions are often HTML written as text. */
        fun plain(text: String?): String? = text.orEmpty()
            .replace(BREAK, "\n")
            .replace(TAG, "")
            .replace(ENTITY) { match -> decode(match.groupValues[1]) ?: match.value }
            .lines().map { it.replace(Regex("[\\s\\u00A0]+"), " ").trim() }.filter(String::isNotEmpty)
            .joinToString("\n").ifEmpty { null }

        private fun decode(entity: String): String? {
            if (!entity.startsWith("#")) return NAMED[entity]
            val code = if (entity[1] in "xX") entity.drop(2).toIntOrNull(16) else entity.drop(1).toIntOrNull()
            return code?.takeIf(Character::isValidCodePoint)?.let { String(Character.toChars(it)) }
        }

        /** Some programs write the year 101 when they do not know it. */
        fun year(date: String?): Int? = date?.let(YEAR::find)?.value?.toInt()
    }
}
