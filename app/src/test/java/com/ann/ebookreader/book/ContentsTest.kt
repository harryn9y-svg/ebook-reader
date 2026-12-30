package com.ann.ebookreader.book

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContentsTest {

    private val contents = Contents(listOf("Một", "Hai", "Hai, phần b", "Ba").mapIndexed { i, title -> TocEntry(title, i, "", 0) }, listOf(3, 10, 10, 20))

    @Test
    fun findsTheEntryOfAPage() {
        assertNull(contents.titleAt(2))
        assertEquals("Một", contents.titleAt(3))
        assertEquals("Hai", contents.titleAt(19))
        assertEquals("Ba", contents.titleAt(500))
        assertNull(Contents().titleAt(1))
    }

    @Test
    fun goesFromChapterToChapter() {
        assertEquals(3, contents.nextStart(1))
        assertEquals(20, contents.nextStart(10))
        assertNull(contents.nextStart(20))
        // First to the beginning of this chapter, from there to the one before.
        assertEquals(10, contents.previousStart(12))
        assertEquals(3, contents.previousStart(10))
        assertNull(contents.previousStart(3))
    }
}
