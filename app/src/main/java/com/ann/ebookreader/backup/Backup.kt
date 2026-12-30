package com.ann.ebookreader.backup

import com.ann.ebookreader.bookmarks.Bookmark
import com.ann.ebookreader.bookmarks.Bookmarks
import com.ann.ebookreader.highlights.Highlight
import com.ann.ebookreader.highlights.Highlights
import com.ann.ebookreader.library.BookName
import com.ann.ebookreader.library.BookNames
import com.ann.ebookreader.library.CollectionData
import com.ann.ebookreader.library.CollectionRows
import com.ann.ebookreader.progress.ReadingLog
import com.ann.ebookreader.progress.ReadingPlace
import com.ann.ebookreader.storage.TextTable

/**
 * Everything the reader made: bookmarks, highlights, places, statistics, names, collections, settings. Books are not part of it; they
 * are recognised by their content, so what belongs to a book is there again once the book is.
 */
data class Backup(
    val bookmarks: List<Bookmark> = emptyList(),
    val places: Map<String, ReadingPlace> = emptyMap(),
    val log: ReadingLog = ReadingLog(),
    val names: Map<String, BookName> = emptyMap(),
    val highlights: List<Highlight> = emptyList(),
    /** As in ReaderSettings.toMap. */
    val settings: Map<String, String> = emptyMap(),
    val collections: CollectionData = CollectionData(),
    /** Paths of the folders that are scanned. */
    val folders: List<String> = emptyList(),
    /** What was changed for single books, as BookSettings keeps it. */
    val bookSettings: Map<String, String> = emptyMap(),
) {
    fun encode(): String {
        fun List<List<String>>.named(name: String) = map { listOf(name) + it }
        return TextTable.encode(
            listOf(listOf(MAGIC, "$VERSION")) +
                Bookmarks.rows(bookmarks).named(BOOKMARK) +
                Highlights.rows(highlights).named(HIGHLIGHT) +
                places.map { (book, p) ->
                    listOf(PLACE, book, p.text.orEmpty(), "${p.page}", "${p.offset}", p.progress?.toString().orEmpty(), "${p.readAt}", p.chapter.orEmpty())
                } +
                log.rows().named(LOG) +
                BookNames.rows(names).named(NAME) +
                settings.map { (key, value) -> listOf(SETTING, key, value) } +
                CollectionRows.rows(collections).named(COLLECTION) +
                folders.map { listOf(FOLDER, it) } +
                bookSettings.map { (book, own) -> listOf(BOOK_SETTINGS, book, own) },
        )
    }

    companion object {
        private const val MAGIC = "ebook-reader-backup"

        /** By the [start] of a file: a backup is a text file too, but not a book. */
        fun isBackup(start: String) = start.startsWith(MAGIC)

        private const val VERSION = 1
        private const val BOOKMARK = "bookmark"
        private const val HIGHLIGHT = "highlight"
        private const val PLACE = "place"
        private const val LOG = "log"
        private const val NAME = "name"
        private const val SETTING = "setting"
        private const val COLLECTION = "collection"
        private const val FOLDER = "folder"
        private const val BOOK_SETTINGS = "book settings"

        /** Null when [text] is not a backup of this app. Damaged rows are skipped, and so are the words that earlier versions kept. */
        fun decode(text: String): Backup? {
            // Some apps that pass files on put a byte order mark in front.
            val rows = TextTable.decode(text.removePrefix("\uFEFF").replace("\r\n", "\n"))
            if (rows.firstOrNull()?.firstOrNull() != MAGIC) return null
            val byName = rows.drop(1).filter { it.size > 1 }.groupBy({ it[0] }, { it.drop(1) })
            return Backup(
                bookmarks = Bookmarks.of(byName[BOOKMARK].orEmpty()),
                places = byName[PLACE].orEmpty().filter { it.size >= 6 }.associate {
                    it[0] to ReadingPlace(
                        text = it[1].ifEmpty { null },
                        page = it[2].toIntOrNull() ?: 0,
                        offset = it[3].toFloatOrNull() ?: 0f,
                        progress = it[4].toFloatOrNull(),
                        readAt = it[5].toLongOrNull() ?: 0,
                        chapter = it.getOrNull(6)?.ifEmpty { null },
                    )
                },
                log = ReadingLog.of(byName[LOG].orEmpty()),
                names = BookNames.of(byName[NAME].orEmpty()),
                highlights = Highlights.of(byName[HIGHLIGHT].orEmpty()),
                settings = byName[SETTING].orEmpty().filter { it.size >= 2 }.associate { it[0] to it[1] },
                collections = CollectionRows.of(byName[COLLECTION].orEmpty()),
                folders = byName[FOLDER].orEmpty().map { it[0] }.filter { it.startsWith("/") && '\n' !in it },
                bookSettings = byName[BOOK_SETTINGS].orEmpty().filter { it.size >= 2 }.associate { it[0] to it[1] },
            )
        }
    }
}
