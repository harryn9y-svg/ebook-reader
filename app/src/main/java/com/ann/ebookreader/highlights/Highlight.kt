package com.ann.ebookreader.highlights

/** The colors to mark text with. Their names are kept in files, [css] is how reader.js knows them. */
enum class HighlightColor(val css: String) { PINK("pink"), GREEN("green"), BLUE("blue"), PURPLE("purple") }

/** Marked text in a text book. */
data class Highlight(
    val book: String,
    /** The file of the book, from 0. */
    val chapter: Int,
    /** The first letter, counted in the text of the chapter like in the search of reader.js. */
    val start: Int,
    val length: Int,
    val color: HighlightColor,
    /** The marked words, cut when there are very many. */
    val text: String,
    /** From 1, as shown to the reader. */
    val page: Int,
    /** The name in the table of contents, null when the book has none. */
    val title: String? = null,
    /** Milliseconds since 1970. */
    val createdAt: Long,
) {
    val end: Int get() = start + length

    /** No two highlights of a book begin at the same letter. */
    val key: String get() = "$book $chapter $start"

    fun overlaps(other: Highlight): Boolean =
        book == other.book && chapter == other.chapter && start < other.end && other.start < end
}

/** The highlights of one book, in the order of its text. */
data class HighlightedBook(val book: String, val highlights: List<Highlight>) {

    /** The ones made last, the newest first. */
    fun latest(): List<Highlight> = highlights.sortedByDescending(Highlight::createdAt).take(Highlights.LATEST)
}

object Highlights {

    /** How many of a book are shown before all are asked for. */
    const val LATEST = 2

    private val inText = compareBy(Highlight::chapter, Highlight::start)

    fun of(list: List<Highlight>, book: String): List<Highlight> = list.filter { it.book == book }.sortedWith(inText)

    /** The page already made [new] as long as those it touches together, so they are replaced. */
    fun put(list: List<Highlight>, new: Highlight): List<Highlight> = list.filterNot(new::overlaps) + new

    fun recolor(list: List<Highlight>, key: String, color: HighlightColor): List<Highlight> =
        list.map { if (it.key == key) it.copy(color = color) else it }

    /** Undoes that [old] was taken out of place [index]. What was marked there since then stays. */
    fun putBack(list: List<Highlight>, old: Highlight, index: Int): List<Highlight> =
        if (list.any(old::overlaps)) list else list.toMutableList().apply { add(index.coerceIn(0, size), old) }

    /** All of [list], and what [other] has in places that are not marked yet. */
    fun merge(list: List<Highlight>, other: List<Highlight>): List<Highlight> {
        val taken = list.groupByTo(HashMap(), Highlight::book) { it }
        val added = other.filter { new ->
            val here = taken.getOrPut(new.book) { mutableListOf() }
            here.none(new::overlaps).also { if (it) here += new }
        }
        return list + added
    }

    /** By book, the one marked last first. Only of [books], and of one [color] unless it is null. */
    fun byBook(list: List<Highlight>, books: Set<String>, color: HighlightColor? = null): List<HighlightedBook> =
        list.filter { it.book in books && (color == null || it.color == color) }
            .groupBy(Highlight::book)
            .map { (book, its) -> HighlightedBook(book, its.sortedWith(inText)) }
            .sortedByDescending { shown -> shown.highlights.maxOf(Highlight::createdAt) }

    fun rows(list: List<Highlight>): List<List<String>> = list.map {
        listOf(it.book, "${it.chapter}", "${it.start}", "${it.length}", it.color.name, it.text, "${it.page}", it.title.orEmpty(), "${it.createdAt}")
    }

    fun of(rows: List<List<String>>): List<Highlight> = rows.mapNotNull { row ->
        if (row.size < 9) return@mapNotNull null
        Highlight(
            book = row[0],
            chapter = row[1].toIntOrNull()?.takeIf { it >= 0 } ?: return@mapNotNull null,
            start = row[2].toIntOrNull()?.takeIf { it >= 0 } ?: return@mapNotNull null,
            length = row[3].toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null,
            color = HighlightColor.entries.find { it.name == row[4] } ?: HighlightColor.PINK,
            text = row[5],
            page = row[6].toIntOrNull() ?: return@mapNotNull null,
            title = row[7].ifEmpty { null },
            createdAt = row[8].toLongOrNull() ?: return@mapNotNull null,
        )
    }
}
