package com.ann.ebookreader.reader

import org.junit.Assert.assertEquals
import org.junit.Test

class TextPagesTest {

    private val sizes = listOf(500L, 30_000L, 1L, 100_000L, 7_000L)
    private val pages = TextPages(sizes)

    @Test
    fun goingToAPageShowsThatPage() {
        val total = sizes.sum().toDouble()
        for (page in 1..pages.count) {
            val place = pages.place(page)
            val progress = (sizes.take(place.chapter).sum() + place.fraction * sizes[place.chapter]) / total
            assertEquals(page, pages.pageAt(progress.toFloat()))
        }
    }

    @Test
    fun endsAndOddInputsStayInside() {
        assertEquals(1, pages.pageAt(0f))
        assertEquals(pages.count, pages.pageAt(1f))
        assertEquals(sizes.lastIndex, pages.place(9999).chapter)
        assertEquals(0, pages.place(-3).chapter)
        assertEquals(1, TextPages(emptyList()).count)
        assertEquals(0, TextPages(emptyList()).place(1).chapter)
    }
}
