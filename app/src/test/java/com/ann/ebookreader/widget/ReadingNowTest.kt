package com.ann.ebookreader.widget

import com.ann.ebookreader.book.BookFormat
import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.progress.BookList
import com.ann.ebookreader.progress.ReadingLog
import com.ann.ebookreader.progress.ReadingPlace
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadingNowTest {

    private val today = LocalDate.of(2026, 12, 25)

    private fun book(id: String, pages: Boolean = false) =
        StoredBook(id, "Sách $id", null, if (pages) BookFormat.PDF else BookFormat.EPUB, File(id), hasPages = pages)

    private val books = listOf(book("a"), book("b"), book("c", pages = true), book("d"), book("e"))
    private val places = mapOf(
        "a" to ReadingPlace(progress = 0.125f, readAt = 1, chapter = "Chí Phèo"),
        "b" to ReadingPlace(progress = 1f, readAt = 9),
        "c" to ReadingPlace(page = 11, progress = 11 / 40f, readAt = 5),
        "d" to ReadingPlace(progress = 0.5f, readAt = 3),
        "e" to ReadingPlace(),
    )

    private fun now(log: ReadingLog = ReadingLog()) = ReadingNow.of(books, places, log, today)

    @Test
    fun booksBeingReadComeLastReadFirst() {
        assertEquals(listOf("c", "d", "a"), now().books.map { it.id })
        assertEquals(BookNow("a", "Sách a", 12, hasPages = false, chapter = "Chí Phèo"), now().books.last())
    }

    @Test
    fun onlyTextCanBeListenedTo() {
        assertEquals("d", now().listen)
        assertNull(ReadingNow.of(books.filter { it.hasPages }, places, ReadingLog(), today).listen)
    }

    @Test
    fun aBookTakenOffTheListIsGoneHereToo() {
        val log = ReadingLog().takeOff(BookList.READING, "c", readAt = 5)
        assertEquals(listOf("d", "a"), now(log).books.map { it.id })
    }

    @Test
    fun pagesAreCountedFromThePlace() {
        assertEquals(12 to 40, now().books.first().let { it.page to it.pageCount })
        for (count in 2..3000) for (page in listOf(1, count / 2, count - 1)) {
            val place = ReadingPlace(page = page, progress = page.toFloat() / count)
            assertEquals(count, BookNow.of(book("c", pages = true), place).pageCount.takeIf { page > 0 } ?: count)
        }
        assertNull("nothing lies before the first one", BookNow.of(book("c", pages = true), ReadingPlace(progress = 0f)).pageCount)
        assertNull("at the end", BookNow.of(book("c", pages = true), ReadingPlace(page = 39, progress = 1f)).pageCount)
    }

    @Test
    fun theDaysInARowEndWithTheDayAfterTheLastOne() {
        val log = ReadingLog().read(today.toEpochDay(), "a", "Sách a", 600)
        assertEquals(1, now(log).streak)
        assertEquals(1, ReadingNow.of(books, places, log, today.plusDays(1)).streak)
        assertEquals(0, ReadingNow.of(books, places, log, today.plusDays(2)).streak)
    }

    @Test
    fun theIconOffersTheLastBook() {
        assertEquals(listOf(Door.READ, Door.LISTEN, Door.LIBRARY, Door.SEARCH), Shortcut.of(now()).map { it.door })
        assertEquals("c", Shortcut.of(now()).first().book)
        assertEquals("d", Shortcut.of(now())[1].book)
        val comics = ReadingNow.of(books.filter { it.hasPages }, places, ReadingLog(), today)
        assertEquals(listOf(Door.READ, Door.LIBRARY, Door.SEARCH), Shortcut.of(comics).map { it.door })
        assertEquals(listOf(Door.LIBRARY, Door.ADD), Shortcut.of(ReadingNow()).map { it.door })
    }

    @Test
    fun longNamesAreCut() {
        assertEquals("Đọc: Tuyển tập Nam Cao", Shortcut.shorten("Đọc: Tuyển tập Nam Cao"))
        val cut = Shortcut.shorten("Đọc: Những người khốn khổ, tập 1")
        assertEquals("Đọc: Những người khốn kh…", cut)
        assertEquals(Shortcut.LONGEST_NAME, cut.length)
    }

    @Test
    fun theWidgetShowsWhatFits() {
        assertEquals(WidgetSize.SMALL, WidgetSize.of(167, 184))
        assertEquals(WidgetSize.WIDE, WidgetSize.of(358, 184))
        assertEquals(WidgetSize.LARGE, WidgetSize.of(358, 296))
        assertEquals("tall but narrow", WidgetSize.SMALL, WidgetSize.of(167, 400))
        assertEquals(WidgetSize.SMALL, WidgetSize.of(60, 60))
    }
}
