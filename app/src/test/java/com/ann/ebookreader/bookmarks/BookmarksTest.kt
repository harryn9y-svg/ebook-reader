package com.ann.ebookreader.bookmarks

import org.junit.Assert.assertEquals
import org.junit.Test

class BookmarksTest {

    private val a = Bookmark("book", "{\"c\":1}", 5, "Mưa\trơi\nđều", 1)
    private val b = Bookmark("book", "{\"c\":0}", 2, "", 2)
    private val other = Bookmark("other", "7", 5, "", 3)

    @Test
    fun aPageHasOneBookmark() {
        val list = Bookmarks.toggle(Bookmarks.toggle(listOf(other), a), b)
        assertEquals(listOf(b, a), Bookmarks.of(list, "book"))
        // Somewhere else on the same page.
        assertEquals(listOf(other, b), Bookmarks.toggle(list, a.copy(place = "x", createdAt = 9)))
    }

    @Test
    fun oneThatWasRemovedComesBackToItsPlace() {
        assertEquals(listOf(a, b, other), Bookmarks.putBack(listOf(a, other), b, 1))
        val again = b.copy(createdAt = 9)
        assertEquals("marked again meanwhile", listOf(a, again), Bookmarks.putBack(listOf(a, again), b, 1))
    }

    @Test
    fun keepsEverythingInRows() {
        val list = listOf(a, b, other)
        assertEquals(list, Bookmarks.of(Bookmarks.rows(list) + listOf(listOf("broken"), listOf("a", "b", "x", "", "1"))))
    }

    @Test
    fun mergingTwiceAddsOnce() {
        assertEquals(listOf(a, b), Bookmarks.merge(Bookmarks.merge(listOf(a), listOf(b, a.copy(createdAt = 8))), listOf(b)))
    }
}
