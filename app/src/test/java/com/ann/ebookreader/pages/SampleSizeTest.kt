package com.ann.ebookreader.pages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleSizeTest {

    @Test
    fun keepsPagesSharp() {
        assertEquals(1, ComicPages.sampleSize(1600, 2400, 1220))
        assertEquals(2, ComicPages.sampleSize(3000, 4000, 1220))
    }

    @Test
    fun veryLongStripStaysDrawable() {
        val sample = ComicPages.sampleSize(1080, 40_000, 1220)
        assertTrue(40_000 / sample <= 16_000)
        assertTrue((1080L / sample) * (40_000 / sample) <= 16_000_000)
    }
}
