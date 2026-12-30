package com.ann.ebookreader.highlights

import org.junit.Assert.assertEquals
import org.junit.Test

class HighlightsTest {

    private fun mark(book: String, chapter: Int, start: Int, length: Int, at: Long, color: HighlightColor = HighlightColor.GREEN) =
        Highlight(book, chapter, start, length, color, "Chữ\tđã tô\nở $start", 3, "Chương 1".takeIf { chapter > 0 }, at)

    private val a = mark("x", 1, 10, 5, 1)
    private val b = mark("x", 0, 50, 5, 2, HighlightColor.PINK)
    private val other = mark("y", 1, 10, 5, 3)

    @Test
    fun aBookShowsItsOwnInTheOrderOfTheText() {
        assertEquals(listOf(b, a), Highlights.of(listOf(a, other, b), "x"))
    }

    @Test
    fun aNewOneReplacesThoseItTouches() {
        val wide = mark("x", 1, 12, 20, 9)
        assertEquals(listOf(b, other, wide), Highlights.put(listOf(a, b, other), wide))
        // Right behind it is not touching.
        val next = mark("x", 1, 15, 5, 9)
        assertEquals(listOf(a, next), Highlights.put(listOf(a), next))
    }

    @Test
    fun changesOne() {
        assertEquals(listOf(a.copy(color = HighlightColor.BLUE), other), Highlights.recolor(listOf(a, other), a.key, HighlightColor.BLUE))
    }

    @Test
    fun oneThatWasRemovedComesBackToItsPlace() {
        assertEquals(listOf(a, b, other), Highlights.putBack(listOf(a, other), b, 1))
        assertEquals("others are gone too", listOf(a, b), Highlights.putBack(listOf(a), b, 2))
        // The same words were marked again meanwhile.
        val new = mark("x", 0, 52, 9, 9)
        assertEquals(listOf(a, new), Highlights.putBack(listOf(a, new), b, 1))
    }

    @Test
    fun mergingKeepsWhatIsHere() {
        val old = a.copy(color = HighlightColor.PURPLE, start = 8)
        assertEquals(listOf(a, b), Highlights.merge(listOf(a), listOf(old, b, b)))
        assertEquals(listOf(a, b), Highlights.merge(listOf(a, b), listOf(a, b)))
    }

    @Test
    fun groupsByBookTheLatestFirst() {
        val all = listOf(a, b, other)
        assertEquals(listOf(HighlightedBook("y", listOf(other)), HighlightedBook("x", listOf(b, a))), Highlights.byBook(all, setOf("x", "y")))
        assertEquals(listOf(HighlightedBook("x", listOf(b))), Highlights.byBook(all, setOf("x", "y"), HighlightColor.PINK))
        // No longer in the library.
        assertEquals(listOf(HighlightedBook("x", listOf(b, a))), Highlights.byBook(all, setOf("x")))
    }

    @Test
    fun theLatestOfABookComeFirst() {
        val c = mark("x", 0, 1, 2, 0)
        assertEquals(listOf(b, a), HighlightedBook("x", listOf(c, b, a)).latest())
    }

    @Test
    fun keepsEverythingInRows() {
        val all = listOf(a, b, other)
        assertEquals(all, Highlights.of(Highlights.rows(all) + listOf(listOf("x"), listOf("x", "1", "-4", "2", "GREEN", "", "1", "", "1"))))
        val unknown = Highlights.rows(listOf(a)).map { row -> row.map { if (it == "GREEN") "GOLD" else it } }
        assertEquals(listOf(a.copy(color = HighlightColor.PINK)), Highlights.of(unknown))
    }
}
