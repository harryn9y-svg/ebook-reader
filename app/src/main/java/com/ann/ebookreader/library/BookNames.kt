package com.ann.ebookreader.library

import com.ann.ebookreader.book.NaturalOrder
import com.ann.ebookreader.book.StoredBook

/** What the reader calls a book, instead of what its file says. */
data class BookName(val title: String, val author: String?)

/**
 * The names given by hand, by the id of the book. They are kept apart from the library, which goes on knowing
 * the names in the files: a scan can neither undo them nor take a renamed book for another one.
 */
object BookNames {

    fun apply(books: List<StoredBook>, names: Map<String, BookName>): List<StoredBook> =
        if (books.none { it.id in names }) books else books.map { apply(it, names) }.sortedWith(compareBy(NaturalOrder) { it.title })

    fun apply(book: StoredBook, names: Map<String, BookName>): StoredBook =
        names[book.id]?.let { book.copy(title = it.title, author = it.author) } ?: book

    /** [stored] is the book as the library knows it. A blank title brings back the one of the file. */
    fun rename(names: Map<String, BookName>, stored: StoredBook, title: String, author: String): Map<String, BookName> {
        val name = BookName(title.trim().ifEmpty { stored.title }, author.trim().ifEmpty { null })
        return if (name == BookName(stored.title, stored.author)) names - stored.id else names + (stored.id to name)
    }

    fun rows(names: Map<String, BookName>): List<List<String>> = names.map { (book, name) -> listOf(book, name.title, name.author.orEmpty()) }

    /** Damaged rows are skipped. */
    fun of(rows: List<List<String>>): Map<String, BookName> = rows.filter { it.size >= 2 && it[1].isNotBlank() }
        .associate { it[0] to BookName(it[1], it.getOrNull(2)?.ifEmpty { null }) }
}
