package com.ann.ebookreader.widget

import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.library.Progress
import com.ann.ebookreader.library.Shelf
import com.ann.ebookreader.progress.BookList
import com.ann.ebookreader.progress.ReadingLog
import com.ann.ebookreader.progress.ReadingPlace
import com.ann.ebookreader.progress.ReadingStats
import java.time.LocalDate
import kotlin.math.roundToInt

/** What the home screen of the phone tells about the reading. Equal when nothing there has to change. */
data class ReadingNow(
    /** The last read first, no more than [MOST]. */
    val books: List<BookNow> = emptyList(),
    /** The text book read last, to go on listening to. */
    val listen: String? = null,
    val streak: Int = 0,
) {
    companion object {
        const val MOST = 3

        fun of(books: List<StoredBook>, places: Map<String, ReadingPlace>, log: ReadingLog, today: LocalDate): ReadingNow {
            val progress = places.mapNotNull { (book, place) -> Progress.of(place)?.let { book to it } }.toMap()
            val reading = Shelf.reading(books, progress, log.takenOff(BookList.READING))
            return ReadingNow(
                books = reading.take(MOST).map { BookNow.of(it, places.getValue(it.id)) },
                listen = reading.firstOrNull { !it.hasPages }?.id,
                streak = ReadingStats.of(log, today).streak,
            )
        }
    }
}

data class BookNow(
    val id: String,
    val title: String,
    val percent: Int,
    /** Only text can be read aloud. */
    val hasPages: Boolean,
    val chapter: String? = null,
    /** From 1. */
    val page: Int = 1,
    /** Null when it cannot be told from the place. */
    val pageCount: Int? = null,
) {
    companion object {
        fun of(book: StoredBook, place: ReadingPlace): BookNow {
            val progress = place.progress ?: 0f
            return BookNow(
                id = book.id,
                title = book.title,
                percent = (progress * 100).toInt(),
                hasPages = book.hasPages,
                chapter = place.chapter,
                page = place.page + 1,
                // The progress of a book of pages is the part of them that lies before this one.
                pageCount = if (place.page > 0 && progress > 0) (place.page / progress).roundToInt().takeIf { it > place.page } else null,
            )
        }
    }
}

/** The ways to show the widget, by the least room in dp that each one needs. */
enum class WidgetSize(val width: Int, val height: Int) {
    SMALL(100, 100),
    WIDE(230, 100),
    LARGE(230, 250);

    companion object {
        fun of(width: Int, height: Int): WidgetSize = entries.last { it == SMALL || (width >= it.width && height >= it.height) }
    }
}

/** What a long press on the icon of the app offers. */
data class Shortcut(val door: Door, val book: String? = null, val title: String = "") {
    companion object {
        /** Android shows no more than four, and asks for names of up to 25 letters. */
        const val LONGEST_NAME = 25

        fun of(now: ReadingNow): List<Shortcut> {
            val last = now.books.firstOrNull() ?: return listOf(Shortcut(Door.LIBRARY), Shortcut(Door.ADD))
            return listOfNotNull(
                Shortcut(Door.READ, last.id, last.title),
                now.listen?.let { Shortcut(Door.LISTEN, it) },
                Shortcut(Door.LIBRARY),
                Shortcut(Door.SEARCH),
            )
        }

        fun shorten(name: String): String = if (name.length <= LONGEST_NAME) name else name.take(LONGEST_NAME - 1).trimEnd() + "…"
    }
}
