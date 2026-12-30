package com.ann.ebookreader.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageRatioTest {

    @Test
    fun pagesKeepTheirOwnShapeAtFirst() {
        assertEquals(1000 to 1500, PageRatio.ORIGINAL.size(1000, 2200, 1.5f))
        assertEquals(1000 to 2200, PageRatio.ORIGINAL.size(2200, 2200, 2.2f))
    }

    @Test
    fun aChosenShapeReplacesTheirOwn() {
        assertEquals(1000 to 2000, PageRatio.R9_18.size(1000, 2200, 1.5f))
        assertEquals(900 to 1200, PageRatio.R3_4.size(900, 2200, 1.5f))
        // Too high for the screen, so less wide.
        assertEquals(900 to 2000, PageRatio.R9_20.size(1000, 2000, 1.5f))
    }

    @Test
    fun doublePagesAreNotPulled() =
        PageRatio.entries.forEach { assertEquals(PageRatio.ORIGINAL.size(1000, 2200, 0.7f), it.size(1000, 2200, 0.7f)) }

    @Test
    fun nothingLeavesTheScreen() {
        for (ratio in PageRatio.entries) for (own in listOf(0.5f, 1f, 1.5f, 4f)) for ((w, h) in listOf(1220 to 2656, 2656 to 1220)) {
            val (width, height) = ratio.size(w, h, own)
            assertTrue("$ratio $own: $width x $height", width in 1..w && height in 1..h)
        }
    }

    @Test
    fun fasterPaperHasAStifferSpring() {
        assertEquals(144f, FlipSpring.stiffness(500), 0.01f)
        assertTrue(FlipSpring.stiffness(280) > FlipSpring.stiffness(500))
    }
}
