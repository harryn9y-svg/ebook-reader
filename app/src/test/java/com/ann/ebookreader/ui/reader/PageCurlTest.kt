package com.ann.ebookreader.ui.reader

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageCurlTest {

    private val steps = (0..40).map { it / 40f }

    private fun assertAt(x: Float, y: Float, point: Offset) {
        assertEquals(x, point.x, 0.2f)
        assertEquals(y, point.y, 0.2f)
    }

    private fun PageCurl.Mesh.points() = (0 until rows).flatMap { row -> (0 until columns).map { place(it, row) } }

    @Test
    fun aPageBeginsFlatAndLeavesTheScreen() {
        val start = PageCurl(400f, 800f, 0f, isOpenBook = false)
        assertAt(390f, 20f, start.over(390f, 20f))
        assertTrue(start.back().isEmpty)
        val end = PageCurl(400f, 800f, 1f, isOpenBook = false)
        assertTrue((end.front().points() + end.back().points()).all { it.x <= 0.2f })
    }

    @Test
    fun aLeafLiesDownOnTheOtherPageExactly() {
        val curl = PageCurl(800f, 400f, 1f, isOpenBook = true)
        assertAt(0f, 0f, curl.over(800f, 0f))
        assertAt(300f, 350f, curl.over(500f, 350f))
        assertEquals(0f, curl.lifted, 0.001f)
    }

    /** Or the paper would come loose. */
    @Test
    fun paperNeverLeavesTheSpine() {
        for (turned in steps) {
            val curl = PageCurl(800f, 400f, turned, isOpenBook = true)
            assertTrue("$turned: ${curl.top} ${curl.bottom}", minOf(curl.top, curl.bottom) >= 400f - 0.01f)
            assertTrue("$turned", maxOf(curl.top, curl.bottom) <= 800f + 0.01f)
        }
    }

    /** What a finger holds is the free side, so it may not turn round or jump. */
    @Test
    fun theFreeSideGoesOneWay() {
        for (isOpenBook in listOf(false, true)) {
            val sides = steps.map { PageCurl(800f, 1000f, it, isOpenBook).over(800f, 500f).x }
            sides.zipWithNext { before, after ->
                assertTrue("$before $after", after <= before + 0.01f)
                assertTrue("$before $after", before - after < 800f / 40 * 2.5f)
            }
        }
    }

    /** The front goes over into the back at the outermost edge, without a gap. */
    @Test
    fun frontAndBackMeet() {
        val curl = PageCurl(400f, 800f, 0.6f, isOpenBook = false)
        val front = curl.front()
        val back = curl.back()
        for (row in 0 until front.rows) assertAt(front.place(front.columns - 1, row).x, front.place(front.columns - 1, row).y, back.place(0, row))
    }
}
