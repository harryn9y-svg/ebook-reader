package com.ann.ebookreader.book

import com.ann.ebookreader.storage.TextTable
import java.io.File
import java.io.IOException

/** What is known about all books of the library below [root], kept in one [file]. Whoever changes a book deletes it first. */
internal class BookIndex(private val file: File, private val root: File) {

    /** Null when there is none. Damaged rows are left out. */
    fun read(): List<StoredBook>? {
        val rows = try {
            if (!file.isFile) return null
            TextTable.decode(file.readText())
        } catch (_: IOException) {
            return null
        }
        if (rows.firstOrNull() != listOf(VERSION)) return null
        return rows.drop(1).mapNotNull(::book)
    }

    /** False when it could not be written. */
    fun write(books: Collection<StoredBook>): Boolean = try {
        val temp = File(file.path + ".new")
        temp.writeText(TextTable.encode(listOf(listOf(VERSION)) + books.map(::row)))
        temp.renameTo(file)
    } catch (_: IOException) {
        false
    }

    fun delete() {
        file.delete()
    }

    private fun row(book: StoredBook) = listOf(
        book.id,
        book.title,
        book.author.orEmpty(),
        book.format.name,
        "${book.hasPages}",
        book.file?.path.orEmpty(),
        "${book.isComic}",
        "${book.addedAt}",
        book.entry.orEmpty(),
        book.print.orEmpty(),
        END,
    )

    private fun book(row: List<String>): StoredBook? {
        if (row.size != 11 || row[10] != END) return null
        return StoredBook(
            id = row[0],
            title = row[1],
            author = row[2].ifEmpty { null },
            format = BookFormat.entries.firstOrNull { it.name == row[3] } ?: return null,
            dir = File(root, row[0]),
            hasPages = row[4].toBoolean(),
            file = row[5].ifEmpty { null }?.let(::File),
            isComic = row[6].toBoolean(),
            addedAt = row[7].toLongOrNull() ?: return null,
            entry = row[8].ifEmpty { null },
            print = row[9].ifEmpty { null },
        )
    }

    private companion object {
        /** Another one whenever a row or the way a book is read from its own file changes. */
        const val VERSION = "2"

        /** A row without it was cut off. */
        const val END = "."
    }
}
