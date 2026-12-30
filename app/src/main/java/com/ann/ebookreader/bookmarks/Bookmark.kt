package com.ann.ebookreader.bookmarks

/** [place] is what the reader of the book needs to come back: a place of reader.js, or a page counted from 0. */
data class Bookmark(
    val book: String,
    val place: String,
    /** From 1, as shown to the reader. */
    val page: Int,
    /** The first words on the page; empty for PDFs and comics. */
    val text: String = "",
    /** Milliseconds since 1970. Tells bookmarks apart. */
    val createdAt: Long,
)

object Bookmarks {

    fun of(list: List<Bookmark>, book: String): List<Bookmark> = list.filter { it.book == book }.sortedWith(compareBy({ it.page }, { it.createdAt }))

    /** Removes the bookmarks of the page [new] is on, or adds [new] when it has none. */
    fun toggle(list: List<Bookmark>, new: Bookmark): List<Bookmark> {
        val others = list.filterNot { it.book == new.book && it.page == new.page }
        return if (others.size < list.size) others else list + new
    }

    /** Undoes that [old] was taken out of place [index]. */
    fun putBack(list: List<Bookmark>, old: Bookmark, index: Int): List<Bookmark> =
        if (list.any { it.book == old.book && it.place == old.place }) list else list.toMutableList().apply { add(index.coerceIn(0, size), old) }

    fun merge(list: List<Bookmark>, other: List<Bookmark>): List<Bookmark> = (list + other).distinctBy { it.book to it.place }

    fun rows(list: List<Bookmark>): List<List<String>> =
        list.map { listOf(it.book, it.place, it.page.toString(), it.text, it.createdAt.toString()) }

    fun of(rows: List<List<String>>): List<Bookmark> = rows.mapNotNull { row ->
        if (row.size < 5) return@mapNotNull null
        Bookmark(row[0], row[1], row[2].toIntOrNull() ?: return@mapNotNull null, row[3], row[4].toLongOrNull() ?: return@mapNotNull null)
    }
}
