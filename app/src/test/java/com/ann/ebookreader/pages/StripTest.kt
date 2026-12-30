package com.ann.ebookreader.pages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StripTest {

    private val most = 20 * 1024 * 1024

    @Test
    fun `only long pages that take much memory are shown in parts`() {
        assertNull("a usual page", Strip.of(1.5f, 1440, most))
        assertNull("a usual page on a wide screen", Strip.of(1.5f, 3000, most))
        assertNull("small enough", Strip.of(5f, 720, most))
        assertEquals(Strip(10), Strip.of(14f, 1080, most))
    }

    @Test
    fun `parts follow each other without a gap from the first line to the last`() {
        val strip = Strip(7)
        assertEquals(0, strip.edge(0, 10_001))
        assertEquals(10_001, strip.edge(7, 10_001))
        val crop = Crop(0f, 0.1f, 0f, 0.2f)
        assertEquals(1000, strip.edge(0, 10_000, crop))
        assertEquals(8000, strip.edge(7, 10_000, crop))
    }

    @Test
    fun `finds the parts on screen`() {
        val strip = Strip(10)
        assertEquals(0..1, strip.between(-500f, 1500f, 10_000f))
        assertEquals(3..3, strip.between(3000f, 4000f, 10_000f))
        assertEquals(9..9, strip.between(9500f, 12_000f, 10_000f))
        assertNull(strip.between(-900f, 0f, 10_000f))
        assertNull(strip.between(10_000f, 12_000f, 10_000f))
    }
}
