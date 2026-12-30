package com.ann.ebookreader.pages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageReaderStateTest {

    private val open = PageReaderState(loading = false, ratios = listOf(1.5f, 1.5f), wholeRatios = listOf(1.5f, 1.5f))
    private val cuts = listOf(Crop(0.1f, 0.2f, 0.1f, 0.2f), Crop.NONE)

    @Test
    fun `margins that were found are cut on screen, and come back`() {
        val cut = open.cut(cuts, isComplete = true)
        assertEquals(cuts, cut.crops)
        assertEquals(1.125f, cut.ratios[0], 0.001f)
        assertEquals(1.5f, cut.ratios[1], 0.001f)
        assertFalse(cut.nothingToCut)
        assertEquals(open, cut.uncut())
    }

    @Test
    fun `only a book that was looked at as a whole has nothing to cut`() {
        val none = listOf(Crop.NONE, Crop.NONE)
        assertFalse(open.cut(none, isComplete = false).nothingToCut)
        assertTrue(open.cut(none, isComplete = true).nothingToCut)
    }

    @Test
    fun `a PDF with a password asks for it, and says when it was wrong`() {
        val asks = PageReaderState().locked(takesPassword = true, wasTyped = false)
        assertEquals(PdfLock.ASKS, asks.lock)
        val wrong = asks.copy(lock = PdfLock.TRIES).locked(takesPassword = true, wasTyped = true)
        assertEquals(PdfLock.WRONG, wrong.lock)
        for (state in listOf(asks, wrong)) {
            assertTrue(state.asksPassword)
            // Nothing of the book works before it is open.
            assertTrue(state.loading)
            assertFalse(state.failed)
        }
    }

    @Test
    fun `one password is tried at a time`() {
        assertFalse(PageReaderState(lock = PdfLock.TRIES).asksPassword)
        assertFalse(open.asksPassword)
    }

    @Test
    fun `an Android that takes no password gives up`() {
        val state = PageReaderState().locked(takesPassword = false, wasTyped = false)
        assertEquals(PdfLock.STAYS, state.lock)
        assertTrue(state.failed)
        assertFalse(state.loading)
        assertFalse(state.asksPassword)
    }

    @Test
    fun `a book without pages stays as it is`() = assertEquals(PageReaderState(), PageReaderState().cut(emptyList(), isComplete = true))
}
