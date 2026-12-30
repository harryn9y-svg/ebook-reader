package com.ann.ebookreader.book

import java.text.Normalizer

/** Finds books by title or author, whether or not the accents are typed. */
object BookSearch {

    private val marks = Regex("\\p{Mn}+")

    fun filter(books: List<StoredBook>, query: String): List<StoredBook> {
        val words = words(query)
        if (words.isEmpty()) return books
        return books.filter { book -> words.all { it in book.plainTitle || it in book.plainAuthor } }
    }

    /** The [items] whose text has every word of [query]. */
    fun <T> filter(items: List<T>, query: String, textOf: (T) -> String): List<T> {
        val words = words(query)
        if (words.isEmpty()) return items
        return items.filter { item ->
            val text = plain(textOf(item))
            words.all { it in text }
        }
    }

    private fun words(query: String) = plain(query).split(' ').filter(String::isNotEmpty)

    /** Small letters without accents. */
    fun plain(text: String) =
        marks.replace(Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD), "").replace('đ', 'd')
}
