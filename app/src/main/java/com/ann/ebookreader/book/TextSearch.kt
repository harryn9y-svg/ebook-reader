package com.ann.ebookreader.book

import java.text.Normalizer

/** One place where the searched words were found. [place] is made for the reader that found it, like the place of a bookmark. */
data class SearchHit(val page: Int, val place: String, val before: String, val match: String, val after: String)

data class SearchState(
    val query: String = "",
    val searching: Boolean = false,
    val hits: List<SearchHit> = emptyList(),
    /** There are more than [TextSearch.MOST] places; only the first are listed. */
    val more: Boolean = false,
)

/** Finds words in the text of a PDF page. Follows the same rules as search() in reader.js. */
object TextSearch {

    const val MOST = 200

    /** Accents and case are ignored, unless the query is typed with accents. */
    fun find(text: String, query: String): List<IntRange> {
        val marks = Normalizer.normalize(query, Normalizer.Form.NFD).any { it == 'đ' || it == 'Đ' || isMark(it) }
        val wanted = comparable(Normalizer.normalize(query, Normalizer.Form.NFC), marks).first.trim()
        if (wanted.isEmpty()) return emptyList()
        val (hay, map) = comparable(text, marks)
        val out = ArrayList<IntRange>()
        var at = hay.indexOf(wanted)
        while (at >= 0) {
            out += map[at]..map[at + wanted.length - 1]
            at = hay.indexOf(wanted, at + wanted.length)
        }
        return out
    }

    fun hit(text: String, found: IntRange, page: Int, place: String) = SearchHit(
        page = page,
        place = place,
        before = clean(text.substring((found.first - 40).coerceAtLeast(0), found.first)),
        match = clean(text.substring(found.first, found.last + 1)),
        after = clean(text.substring(found.last + 1, (found.last + 61).coerceAtMost(text.length))),
    )

    private fun clean(text: String) = text.replace(Regex("\\s+"), " ")

    private fun isMark(c: Char) = Character.getType(c) == Character.NON_SPACING_MARK.toInt()

    /** The text as it is compared, and for each of its letters the offset in the original. */
    private fun comparable(text: String, marks: Boolean): Pair<String, IntArray> {
        val out = StringBuilder(text.length)
        val map = IntArray(text.length)
        var space = true
        text.forEachIndexed { i, c ->
            val letter = when {
                c.isWhitespace() -> if (space) return@forEachIndexed else ' '
                c < '\u0080' || marks -> c.lowercaseChar()
                isMark(c) -> return@forEachIndexed
                c == 'đ' || c == 'Đ' -> 'd'
                else -> Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0].lowercaseChar()
            }
            space = letter == ' '
            map[out.length] = i
            out.append(letter)
        }
        return out.toString() to map
    }
}
